#!/usr/bin/env bash
# 扫描已跟踪文件里的私钥、令牌、主资源中的非空密钥，以及病历类文件名。
# 测试资源里的 jwt-secret / internal-token / password 允许非空。${变量} 占位允许出现在任何位置。
set -euo pipefail

scan() {
  local root="$1"
  local failed=0
  local f line key value

  while IFS= read -r -d '' f; do
    case "$f" in
      *病历*|*身份证*|*报告原文*)
        echo "$f: 文件名像真实病历或报告原文" >&2
        failed=1
        ;;
    esac

    case "$f" in
      *.png|*.jpg|*.jpeg|*.gif|*.webp|*.jar|*.class|*.pdf|*.zip|*.woff|*.ico) continue ;;
    esac

    if grep -qE 'BEGIN [A-Z ]*PRIVATE KEY' "$root/$f"; then
      echo "$f: 含私钥" >&2
      failed=1
    fi

    if grep -qE 'ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|AKIA[0-9A-Z]{16}|xox[baprs]-[A-Za-z0-9-]{10,}|sk-ant-[A-Za-z0-9_-]{10,}|sk-proj-[A-Za-z0-9_-]{10,}' "$root/$f"; then
      echo "$f: 含令牌" >&2
      failed=1
    fi

    case "$f" in
      *.yml|*.yaml|*.properties) ;;
      *) continue ;;
    esac

    while IFS= read -r line || [ -n "$line" ]; do
      if [[ "$line" =~ ^[[:space:]]*(jwt-secret|internal-token|password)[[:space:]]*:[[:space:]]*(.*)$ ]]; then
        key="${BASH_REMATCH[1]}"
        value="${BASH_REMATCH[2]}"
        value="${value%%#*}"
        value="${value%"${value##*[![:space:]]}"}"
        value="${value#"${value%%[![:space:]]*}"}"
        if [ -z "$value" ] || [ "$value" = '""' ] || [ "$value" = "''" ]; then
          continue
        fi
        if [[ "$value" =~ ^\$\{[A-Za-z_][A-Za-z0-9_]*\}$ ]]; then
          continue
        fi
        case "$f" in
          *src/test/resources/*) continue ;;
        esac
        echo "$f: 主资源里的 $key 不是空值或占位" >&2
        failed=1
      fi
    done < "$root/$f"
  done < <(git -C "$root" ls-files -z)

  return "$failed"
}

self_test() {
  local tmp pass_dir fail_dir
  tmp="$(mktemp -d)"
  pass_dir="$tmp/pass"
  fail_dir="$tmp/fail"
  mkdir -p "$pass_dir/src/main/resources" "$pass_dir/src/test/resources" \
    "$fail_dir/src/main/resources" "$fail_dir/src/test/resources"

  printf 'consult:\n  auth:\n    jwt-secret: ""\n    internal-token: ""\n    password: ${STACK_DB_PASSWORD}\n' \
    > "$pass_dir/src/main/resources/application.yml"
  printf 'jwt-secret: consult-dev-jwt-secret-key-32bytes!\ninternal-token: consult-internal\n' \
    > "$pass_dir/src/test/resources/application-test.yml"
  git -C "$pass_dir" init -q
  git -C "$pass_dir" add -A
  scan "$pass_dir"

  printf 'jwt-secret: "not-empty"\n' > "$fail_dir/src/main/resources/application.yml"
  printf 'BEGIN RSA PRIVATE KEY\n' > "$fail_dir/src/test/resources/key.pem"
  printf 'token ghp_abcdefghijklmnopqrst\n' > "$fail_dir/src/test/resources/note.txt"
  mkdir -p "$fail_dir/docs"
  printf 'x\n' > "$fail_dir/docs/张三病历.txt"
  git -C "$fail_dir" init -q
  git -C "$fail_dir" add -A
  set +e
  err="$(scan "$fail_dir" 2>&1)"
  status=$?
  set -e
  if [ "$status" -eq 0 ]; then
    echo "自检失败: 违规样本未被拒绝" >&2
    rm -rf "$tmp"
    exit 1
  fi
  for needle in 主资源 含私钥 含令牌 病历; do
    if ! printf '%s\n' "$err" | grep -q "$needle"; then
      echo "自检失败: 未报告 $needle" >&2
      printf '%s\n' "$err" >&2
      rm -rf "$tmp"
      exit 1
    fi
  done

  rm -rf "$tmp"
  echo "ok: check-secrets 自检"
}

if [ "${1:-}" = "--self-test" ]; then
  self_test
  exit 0
fi

root="${1:-.}"
if [ ! -d "$root/.git" ] && ! git -C "$root" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  echo "不是 git 工作区: $root" >&2
  exit 2
fi
scan "$root"
echo "ok: 未发现私钥、令牌、主资源密钥或病历文件名"
