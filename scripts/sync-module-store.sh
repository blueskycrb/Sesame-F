#!/usr/bin/env bash
# 将主仓库某个 Release 的签名 APK 同步发布到 Xposed 模块商店仓库
# （Xposed-Modules-Repo/<applicationId>），与 .github/workflows/sync-lsposed-repo.yml 行为一致。
#
# 用法：
#   scripts/sync-module-store.sh \
#     --main-repo Daqinshihuang/Sesame-F \
#     --xposed-repo Xposed-Modules-Repo/io.github.daqinshihuang.sesame \
#     [--tag v1.9.0] [--token <PAT>]
#
# 说明：
#   - 读取主仓库使用当前 gh 登录态（CI 中为 GITHUB_TOKEN）；
#   - 写入模块商店仓库使用 --token 或环境变量 LSPOSED_REPO_TOKEN，需有目标仓库写权限；
#   - 省略 --tag 时取主仓库 Release 列表第一条（与 CI 行为一致）。
set -euo pipefail

usage() {
  local code="${1:-2}"
  cat >&2 <<'EOF'
用法：scripts/sync-module-store.sh --main-repo <owner/repo> --xposed-repo <owner/repo> [--tag <tag>] [--token <PAT>]

  --main-repo    主仓库，例如 Daqinshihuang/Sesame-F
  --xposed-repo  模块商店仓库，例如 Xposed-Modules-Repo/io.github.daqinshihuang.sesame
  --tag          主仓库 Release 的 tag；省略则取最新一条
  --token        目标仓库 Token；也可用环境变量 LSPOSED_REPO_TOKEN
  -h, --help     显示本帮助
EOF
  exit "$code"
}

MAIN_REPO=""
XPOSED_REPO=""
SRC_TAG=""
TOKEN="${LSPOSED_REPO_TOKEN:-}"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --main-repo)   MAIN_REPO="${2:-}"; shift 2 ;;
    --xposed-repo) XPOSED_REPO="${2:-}"; shift 2 ;;
    --tag)         SRC_TAG="${2:-}"; shift 2 ;;
    --token)       TOKEN="${2:-}"; shift 2 ;;
    -h|--help)     usage 0 ;;
    *) echo "未知参数：$1" >&2; usage ;;
  esac
done

if [[ ! "$MAIN_REPO" =~ ^[^/]+/[^/]+$ || ! "$XPOSED_REPO" =~ ^[^/]+/[^/]+$ ]]; then
  echo "必须提供 --main-repo 与 --xposed-repo（owner/repo 形式）。" >&2
  usage
fi
if [[ -z "$TOKEN" ]]; then
  echo "缺少目标仓库 Token：请传 --token 或设置 LSPOSED_REPO_TOKEN。" >&2
  exit 2
fi
if ! command -v gh >/dev/null 2>&1; then
  echo "未找到 gh，请先安装 GitHub CLI。" >&2
  exit 1
fi

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

# 主仓库读取依赖当前 gh 登录态，不能把目标仓库 Token 混进来
unset GH_TOKEN || true

find_aapt() {
  if [[ -n "${AAPT:-}" && -x "${AAPT}" ]]; then
    printf '%s\n' "$AAPT"; return 0
  fi
  local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  if [[ -n "$sdk" && -d "$sdk/build-tools" ]]; then
    local found
    found="$(ls "$sdk"/build-tools/*/aapt 2>/dev/null | sort -V | tail -n 1 || true)"
    if [[ -n "$found" ]]; then
      printf '%s\n' "$found"; return 0
    fi
  fi
  command -v aapt 2>/dev/null || true
}

echo "==> 解析主仓库 Release"
if [[ -z "$SRC_TAG" ]]; then
  SRC_TAG="$(gh release list --repo "$MAIN_REPO" --limit 1 --json tagName --jq '.[0].tagName')"
  [[ -n "$SRC_TAG" ]] || { echo "$MAIN_REPO 中没有 Release。" >&2; exit 1; }
fi
echo "    来源 Release：$SRC_TAG"

echo "==> 下载签名 APK"
mkdir -p "$WORK/apks"
gh release download "$SRC_TAG" --repo "$MAIN_REPO" --dir "$WORK/apks" --pattern '*.apk'
ls -l "$WORK/apks"
if ! compgen -G "$WORK/apks/*.apk" >/dev/null; then
  echo "该 Release 没有 .apk 附件。" >&2
  exit 1
fi

echo "==> 读取 versionCode / versionName"
AAPT_BIN="$(find_aapt)"
if [[ -z "$AAPT_BIN" ]]; then
  echo "未找到 aapt：请设置 ANDROID_HOME/ANDROID_SDK_ROOT，或用 AAPT 指定路径。" >&2
  exit 1
fi
FIRST_APK="$(ls "$WORK"/apks/*.apk | head -n 1)"
BADGING="$("$AAPT_BIN" dump badging "$FIRST_APK" | head -n 1)"
VERSION_CODE="$(printf '%s\n' "$BADGING" | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p")"
VERSION_NAME="$(printf '%s\n' "$BADGING" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")"
if [[ -z "$VERSION_CODE" || -z "$VERSION_NAME" ]]; then
  echo "无法从 APK 解析版本：$FIRST_APK" >&2
  exit 1
fi
NEW_TAG="${VERSION_CODE}-${VERSION_NAME}"
echo "    versionCode=$VERSION_CODE versionName=$VERSION_NAME"
echo "    模块商店 Tag：$NEW_TAG"

echo "==> 复制更新说明"
gh release view "$SRC_TAG" --repo "$MAIN_REPO" --json body --jq .body > "$WORK/notes.md"

ORIGINAL_DATE="$(gh api "repos/$MAIN_REPO/commits/$SRC_TAG" --jq '.commit.committer.date')"
[[ -n "$ORIGINAL_DATE" ]] || { echo "无法读取 $SRC_TAG 的提交时间。" >&2; exit 1; }

GIT_CRED='!f() { echo username=x-access-token; echo "password=$TOKEN"; }; f'

if GH_TOKEN="$TOKEN" gh release view "$NEW_TAG" --repo "$XPOSED_REPO" >/dev/null 2>&1; then
  echo "==> 目标 Release 已存在，覆盖上传资产"
  GH_TOKEN="$TOKEN" gh release upload "$NEW_TAG" "$WORK"/apks/*.apk \
    --repo "$XPOSED_REPO" --clobber
else
  echo "==> 克隆模块商店仓库"
  # 凭据走 credential helper，不写进 clone URL，避免 token 落进 .git/config 或日志
  TOKEN="$TOKEN" git -c credential.helper= -c credential.helper="$GIT_CRED" \
    clone "https://github.com/${XPOSED_REPO}.git" "$WORK/xposed_repo"
  (
    cd "$WORK/xposed_repo"
    git config user.name "github-actions[bot]"
    git config user.email "github-actions[bot]@users.noreply.github.com"

    echo "==> 创建附注 Tag 并推送（回填原始提交日期）"
    # -f 必须保留：官方机器人可能已建同名 Tag，需用回填日期的 Tag 覆盖，
    # 否则模块商店按发布时间排序会错位
    GIT_COMMITTER_DATE="$ORIGINAL_DATE" git tag -f -a "$NEW_TAG" -m "Release $NEW_TAG"
    TOKEN="$TOKEN" git -c credential.helper= -c credential.helper="$GIT_CRED" \
      push -f origin "$NEW_TAG"
  )

  echo "==> 创建模块商店 Release"
  GH_TOKEN="$TOKEN" gh release create "$NEW_TAG" "$WORK"/apks/*.apk \
    --repo "$XPOSED_REPO" \
    --verify-tag \
    --title "$VERSION_NAME" \
    --notes-file "$WORK/notes.md"
fi

echo
echo "完成：https://github.com/$XPOSED_REPO/releases/tag/$NEW_TAG"
echo "校验：sha256sum 下载得到的 APK，应与主仓库同一版本一致。"
