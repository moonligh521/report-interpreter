#!/usr/bin/env bash
# 合并说明里要有一份写了命令和退出码的 04-脚本验收.md，或者一段非空的验收豁免。
set -euo pipefail

strip_comments() {
  awk '
    BEGIN { hiding = 0 }
    {
      line = $0
      out = ""
      while (length(line) > 0) {
        if (hiding) {
          close_at = index(line, "-->")
          if (close_at == 0) {
            line = ""
            break
          }
          line = substr(line, close_at + 3)
          hiding = 0
        } else {
          open_at = index(line, "<!--")
          if (open_at == 0) {
            out = out line
            line = ""
            break
          }
          out = out substr(line, 1, open_at - 1)
          line = substr(line, open_at + 4)
          hiding = 1
        }
      }
      if (!hiding) print out
    }
  '
}

exemption_text() {
  awk '
    /^## 验收豁免[[:space:]]*$/ { take = 1; next }
    take && /^## / { exit }
    take { print }
  '
}

has_command_and_exit() {
  local file="$1"
  grep -q '退出码' "$file" || return 1
  grep -qE '`[^`[:space:]][^`]*`' "$file" || return 1
  grep -qE '\|[[:space:]]*[0-9]+[[:space:]]*\|' "$file" && return 0
  grep -qE '退出码[[:space:]]*[:：][[:space:]]*[0-9]+' "$file"
}

check_body() {
  local body_file="$1"
  local root="$2"
  local stripped path rel found=0
  stripped="$(strip_comments < "$body_file")"

  while IFS= read -r path; do
    [ -z "$path" ] && continue
    found=1
    rel="${path#./}"
    case "$rel" in
      ../*|*/../*) echo "验收单路径不允许跳出仓库: $rel" >&2; return 1 ;;
    esac
    if [ ! -f "$root/$rel" ]; then
      echo "验收单不存在: $rel" >&2
      return 1
    fi
    if ! has_command_and_exit "$root/$rel"; then
      echo "验收单缺少命令或退出码: $rel" >&2
      return 1
    fi
  done < <(printf '%s\n' "$stripped" | grep -oE 'docs/产研/[^[:space:]<>]+/04-脚本验收\.md' | sort -u)

  if [ "$found" -eq 1 ]; then
    echo "ok: 脚本验收单"
    return 0
  fi

  local reason
  reason="$(printf '%s\n' "$stripped" | exemption_text | sed '/^[[:space:]]*$/d')"
  if [ -n "$reason" ]; then
    echo "ok: 验收豁免"
    return 0
  fi

  echo "合并说明里没有 04-脚本验收.md 路径，验收豁免也是空的" >&2
  return 1
}

self_test() {
  local tmp
  tmp="$(mktemp -d)"
  mkdir -p "$tmp/repo/docs/产研/样例"
  cat > "$tmp/repo/docs/产研/样例/04-脚本验收.md" <<'EOF'
| 命令 | 退出码 |
| --- | --- |
| `mvn -B verify` | 0 |
EOF

  cat > "$tmp/with-doc.md" <<'EOF'
见 docs/产研/样例/04-脚本验收.md
<!-- docs/产研/不存在/04-脚本验收.md -->
EOF
  check_body "$tmp/with-doc.md" "$tmp/repo"

  cat > "$tmp/empty.md" <<'EOF'
## 验收豁免

<!-- 只留注释 -->
EOF
  if check_body "$tmp/empty.md" "$tmp/repo"; then
    echo "自检失败: 空豁免被放过" >&2
    rm -rf "$tmp"
    exit 1
  fi

  cat > "$tmp/reason.md" <<'EOF'
## 验收豁免

只改了规则说明，没有行为变化。
EOF
  check_body "$tmp/reason.md" "$tmp/repo"

  printf 'docs/产研/样例/04-脚本验收.md\n' > "$tmp/missing-evidence.md"
  printf '没有退出码\n' > "$tmp/repo/docs/产研/样例/04-脚本验收.md"
  if check_body "$tmp/missing-evidence.md" "$tmp/repo"; then
    echo "自检失败: 缺退出码的验收单被放过" >&2
    rm -rf "$tmp"
    exit 1
  fi

  rm -rf "$tmp"
  echo "ok: check-pr-acceptance 自检"
}

if [ "${1:-}" = "--self-test" ]; then
  self_test
  exit 0
fi

if [ "${1:-}" = "" ] || [ "${2:-}" = "" ]; then
  echo "用法: check-pr-acceptance.sh <合并说明文件> <仓库根> | --self-test" >&2
  exit 2
fi

check_body "$1" "$2"
