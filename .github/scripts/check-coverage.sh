#!/usr/bin/env bash
# 按格子计覆盖率。先能拒绝少一格和空豁免，再对照 matrix.tsv。
# 用法:
#   check-coverage.sh --self-test
#   check-coverage.sh --acceptance <04-脚本验收.md> [--root 仓库根]
set -euo pipefail

MIN_CELLS=107
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
DEFAULT_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
DEFAULT_MATRIX="$DEFAULT_ROOT/.github/coverage/matrix.tsv"
DEFAULT_SPEC="$DEFAULT_ROOT/docs/产研/全仓代码检查/测试检查规范.md"

strip_cr() { tr -d '\r'; }

faces_of() {
  local spec="$1"
  awk -F'|' '
    BEGIN { take = 0 }
    /^## 必须覆盖的面/ { take = 1; next }
    take && /^## / { exit }
    take && /^\| / && $0 !~ /^\| 面 / && $0 !~ /^\| ---/ {
      cell = $2
      sub(/^[[:space:]]+/, "", cell)
      sub(/[[:space:]]+$/, "", cell)
      sub(/`.*/, "", cell)
      sub(/[[:space:]]+$/, "", cell)
      if (cell != "") print cell
    }
  ' "$spec"
}

command_ok() {
  local acceptance="$1"
  local needle="$2"
  awk -F'|' -v needle="$needle" '
    {
      line = $0
      if (index(line, needle) == 0) next
      n = split(line, col, "|")
      for (i = 1; i <= n; i++) {
        gsub(/^[[:space:]]+|[[:space:]]+$/, "", col[i])
        if (col[i] ~ /^[0-9]+$/ && col[i] == "0") { found = 1 }
      }
    }
    END { exit found ? 0 : 1 }
  ' "$acceptance"
}

declare -A CLASS_FILES

index_tests() {
  local root="$1"
  local file base
  CLASS_FILES=()
  while IFS= read -r file; do
    base="$(basename "$file" .java)"
    CLASS_FILES["$base"]="$file"
  done < <(find "$root" \
    \( -name .git -o -name target -o -name node_modules \) -prune -o \
    -type f -path '*/src/test/java/*.java' -print)
}

score() {
  local root="$1"
  local matrix="$2"
  local spec="$3"
  local acceptance="$4"
  local min_cells="$5"
  local require_mysql="${6:-1}"
  local failed=0
  local covered=0
  local exempt=0
  local total=0
  local mvn_ok=0
  local stack_ok=0
  local face id method exemption class file

  index_tests "$root"
  if [ -n "$acceptance" ]; then
    if command_ok "$acceptance" "mvn "; then mvn_ok=1; fi
    if command_ok "$acceptance" "run-registration-stack"; then stack_ok=1; fi
  fi

  while IFS= read -r face; do
    [ -z "$face" ] && continue
    if ! awk -F'\t' -v face="$face" 'index($1, face) == 1 { found = 1 } END { exit found ? 0 : 1 }' "$matrix"; then
      echo "少一格: 必须覆盖的面「$face」在矩阵里没有格子" >&2
      failed=1
    fi
  done < <(faces_of "$spec")

  total="$(awk 'NF && $0 !~ /^#/ { n++ } END { print n + 0 }' "$matrix")"
  if [ "$total" -lt "$min_cells" ]; then
    echo "少一格: 矩阵有 $total 格，至少要 $min_cells 格" >&2
    failed=1
  fi

  while IFS="$(printf '\t')" read -r id method exemption; do
    [ -z "${id:-}" ] && continue
    case "$id" in \#*) continue ;; esac
    method="${method:-}"
    exemption="${exemption:-}"
    exemption="${exemption#"${exemption%%[![:space:]]*}"}"
    exemption="${exemption%"${exemption##*[![:space:]]}"}"
    method="${method#"${method%%[![:space:]]*}"}"
    method="${method%"${method##*[![:space:]]}"}"
    if [ -n "$exemption" ]; then
      exempt=$((exempt + 1))
      continue
    fi
    if [ -z "$method" ]; then
      echo "豁免理由为空: $id" >&2
      failed=1
      continue
    fi
    class="${method%%.*}"
    local_method="${method#*.}"
    if [ "$class" = "$local_method" ] || [ -z "$local_method" ]; then
      echo "方法写不成 类.方法: $id $method" >&2
      failed=1
      continue
    fi
    file="${CLASS_FILES[$class]:-}"
    if [ -z "$file" ] || ! grep -q "void ${local_method}(" "$file"; then
      echo "测试方法不存在: $id $method" >&2
      failed=1
      continue
    fi
    if [ "$require_mysql" -eq 1 ]; then
      if ! grep -q 'ActiveProfiles("registration")' "$file" || ! grep -q 'REPORT_STACK' "$file"; then
        echo "不是 MySQL 测试: $id $method" >&2
        failed=1
        continue
      fi
      if ! grep -q 'StackHttp' "$file"; then
        echo "不是真实 HTTP: $id $method" >&2
        failed=1
        continue
      fi
      if ! grep -q 'jdbc\.' "$file"; then
        echo "没有查库: $id $method" >&2
        failed=1
        continue
      fi
      if [ "$stack_ok" -ne 1 ]; then
        echo "不在本次已通过的 MySQL 命令里: $id $method" >&2
        failed=1
        continue
      fi
    elif grep -q 'REPORT_STACK' "$file"; then
      if [ "$stack_ok" -ne 1 ]; then
        echo "不在本次已通过的命令里: $id $method" >&2
        failed=1
        continue
      fi
    elif [ "$mvn_ok" -ne 1 ]; then
      echo "不在本次已通过的命令里: $id $method" >&2
      failed=1
      continue
    fi
    covered=$((covered + 1))
  done < <(strip_cr < "$matrix")

  local denom=$((total - exempt))
  if [ "$denom" -lt 0 ]; then denom=0; fi
  echo "覆盖率: $covered / $denom"
  echo "豁免: $exempt"
  if [ "$failed" -ne 0 ]; then
    return 1
  fi
  if [ "$covered" -ne "$denom" ]; then
    echo "覆盖率不是 100%" >&2
    return 1
  fi
  return 0
}

self_test() {
  local tmp face_spec matrix acceptance root
  tmp="$(mktemp -d)"
  root="$tmp/repo"
  mkdir -p "$root/src/test/java" "$tmp/docs"
  cat > "$root/src/test/java/SampleTest.java" <<'EOF'
class SampleTest {
    void coveredCell() {}
}
EOF
  cat > "$tmp/docs/spec.md" <<'EOF'
## 必须覆盖的面

| 面 | 正向 | 负向 | 边界 |
| --- | --- | --- | --- |
| 样例面 | 有 | 有 | 有 |
EOF
  printf '样例面-正向-有\tSampleTest.coveredCell\t\n' > "$tmp/full.tsv"
  printf '| `mvn -B test` | 0 |\n' > "$tmp/acceptance.md"
  score "$root" "$tmp/full.tsv" "$tmp/docs/spec.md" "$tmp/acceptance.md" 1 0

  printf '别的面-正向-有\tSampleTest.coveredCell\t\n' > "$tmp/missing-face.tsv"
  if score "$root" "$tmp/missing-face.tsv" "$tmp/docs/spec.md" "$tmp/acceptance.md" 1 0; then
    echo "自检失败: 少一格被放过" >&2
    rm -rf "$tmp"
    exit 1
  fi

  printf '样例面-正向-有\t\t\n' > "$tmp/empty-exempt.tsv"
  if score "$root" "$tmp/empty-exempt.tsv" "$tmp/docs/spec.md" "$tmp/acceptance.md" 1 0; then
    echo "自检失败: 空豁免被放过" >&2
    rm -rf "$tmp"
    exit 1
  fi

  rm -rf "$tmp"
  echo "ok: check-coverage 自检"
}

if [ "${1:-}" = "--self-test" ]; then
  self_test
  exit 0
fi

acceptance=""
root="$DEFAULT_ROOT"
while [ $# -gt 0 ]; do
  case "$1" in
    --acceptance)
      acceptance="${2:-}"
      shift 2
      ;;
    --root)
      root="${2:-}"
      shift 2
      ;;
    *)
      echo "用法: check-coverage.sh --self-test | --acceptance <04-脚本验收.md> [--root 仓库根]" >&2
      exit 2
      ;;
  esac
done

if [ -z "$acceptance" ]; then
  echo "缺少 --acceptance。把这次 04-脚本验收.md 传进来，脚本才认已通过的命令。" >&2
  exit 2
fi

score "$root" "$DEFAULT_MATRIX" "$DEFAULT_SPEC" "$acceptance" "$MIN_CELLS"
