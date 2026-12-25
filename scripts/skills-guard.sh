#!/usr/bin/env bash
# 技能目录守护：核对 /workspace/.trae/skills 与仓库 skills-backup/ 是否一致。
#
# 背景：技能清单由客户端索引，索引变化时会注入「Added / Removed skills」提示，
# 偶发把仍在磁盘上的技能判成已移除（文件 mtime、md5 都没变）。本脚本让技能原文
# 的唯一权威副本落在仓库里，客户端那份随时可核对、可复原。
#
# 用法：
#   scripts/skills-guard.sh            # 只读核对，有差异退出码 1
#   scripts/skills-guard.sh restore    # 从仓库副本补回缺失/被改动的技能
#
# 只增不删：脚本绝不删除技能目录里的任何文件，多余条目只报告、不处理。
set -euo pipefail

REPO_DIR="${GIT_REPO_DIR:-$(cd "$(dirname "$0")/.." && pwd)}"
SKILLS_DIR="${SKILLS_DIR:-/workspace/.trae/skills}"
BACKUP_DIR="$REPO_DIR/skills-backup"
ACTION="${1:-check}"

case "$ACTION" in
  check|restore) ;;
  *) echo "用法：$0 [check|restore]" >&2; exit 2 ;;
esac

if [ ! -d "$BACKUP_DIR" ]; then
  echo "缺少仓库副本目录：$BACKUP_DIR" >&2
  exit 2
fi

names=$(find "$BACKUP_DIR" -mindepth 1 -maxdepth 1 -type d -printf '%f\n' | sort)
if [ -z "$names" ]; then
  echo "仓库副本目录为空：$BACKUP_DIR" >&2
  exit 2
fi

drift=0
for name in $names; do
  src="$BACKUP_DIR/$name/SKILL.md"
  dst="$SKILLS_DIR/$name/SKILL.md"
  if [ ! -f "$src" ]; then
    echo "仓库副本缺文件：$src" >&2
    drift=1
    continue
  fi
  if [ ! -f "$dst" ]; then
    echo "缺失：$dst"
    drift=1
    if [ "$ACTION" = restore ]; then
      mkdir -p "$SKILLS_DIR/$name"
      cp "$src" "$dst"
      echo "  已从仓库副本恢复 $name"
    fi
  elif ! cmp -s "$src" "$dst"; then
    echo "内容不一致：$dst"
    drift=1
    if [ "$ACTION" = restore ]; then
      cp "$src" "$dst"
      echo "  已用仓库副本覆盖 $name（本地改动如需保留，先从 git 取回）"
    fi
  else
    echo "正常：$name"
  fi
done

if [ "$drift" -eq 0 ]; then
  echo "全部技能在位，且与仓库副本逐字一致"
  exit 0
fi

if [ "$ACTION" = restore ]; then
  echo "已按仓库副本复原；如需再次确认：$0"
  exit 0
fi

echo "存在差异；复原命令：$0 restore" >&2
exit 1
