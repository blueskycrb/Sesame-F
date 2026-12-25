---
name: sesame-f-backup
description: Creates and verifies full disaster-recovery backups of the Sesame-F repository with scripts/backup-sesame.sh (git bundle, source snapshots, release metadata and APKs) and restores from a bundle. Invoke when backing up the project, restoring source or releases, or checking backup integrity.
---

# Sesame-F 备份与恢复（重建版）

> 重建版：原文已丢失，本文件依据 `scripts/backup-sesame.sh` 与 `docs/编译与打包.md` 重写。

仓库：`/workspace/Sesame-F`。备份输出：`/workspace/backup/Sesame-F-<YYYYMMDD>/`。

## 1. 前置条件（不满足就中止，不许绕过）

- **工作区必须干净**：`git status --porcelain` 为空（含未跟踪文件）。
  脚本检测到脏工作区或 `.git/index.lock` 会 `die`，不要为绕过而删锁文件或临时提交。
- 有 GitHub 认证（`GH_TOKEN` 或 `gh auth login`）才会备份元数据、release 列表和 APK；
  无认证时只备份本地 git 数据，并打印警告。
- 沙箱内 GitHub 命令统一加前缀：
  `export GH_CONFIG_DIR=/workspace/.gh-config HTTPS_PROXY=http://127.0.0.1:18080`

## 2. 执行

```bash
cd /workspace/Sesame-F
scripts/backup-sesame.sh            # 仅本地备份
scripts/backup-sesame.sh --upload   # 本地备份 + 上传夸克（需 QUARK_COOKIE）
```

环境变量（全部可选，脚本内绝不硬编码）：

| 变量 | 作用 | 默认 |
| --- | --- | --- |
| `GH_TOKEN` | GitHub token；缺省用 `gh auth` 登录态 | 无 |
| `QUARK_COOKIE` | 夸克网盘 `__pus` cookie，仅 `--upload` 需要，只经命令行传递 | 无 |
| `QUARK_DEST` | 夸克目标路径 | `/备份/Sesame-F` |
| `BACKUP_ROOT` | 备份根目录 | `/workspace/backup` |
| `GITHUB_REPO` | 仓库 | `Daqinshihuang/Sesame-F` |
| `GIT_REPO_DIR` | 本地仓库路径 | 脚本所在仓库根 |

脚本任何一步失败立即退出（`trap ... ERR`），不谎报完成。

## 3. 产物

| 文件 | 内容 |
| --- | --- |
| `Sesame-F-full.bundle` | 全部分支 + tags + 历史 + 上游 remote refs，灾备核心 |
| `Sesame-F-source-main.tar.gz` | main 源码快照（仅 tracked 文件） |
| `Sesame-F-source-merge-gr.tar.gz` | merge-gr 快照（分支存在时） |
| `repo-metadata.json` | 仓库元数据 |
| `releases-list.json` / `all-release-notes.md` | release 列表与全部更新说明 |
| `releases-apks/<tag>/` + `SHA256SUMS.txt` | 各版本签名 APK 及校验和 |
| `wiki.tar.gz` | wiki（有内容时） |
| `BACKUP-README.md` | 清单、校验步骤、恢复方法 |

外层另有 `Sesame-F-backup-<日期>.tar.gz` 与 `.sha256`，**核对哈希，不要手工改名或覆盖已有备份**。

## 4. 备份内不含的东西

- **不在仓库里的文件**：`local.properties`、`*.jks` / `*.keystore` / `*.pem`、签名密码。
  密钥只存在 GitHub Secrets 与作者离线保管，**任何备份包、压缩包、网站上都不放**。
- `/workspace/.trae/skills`：技能原文的长期副本放仓库 `skills-backup/<技能名>/SKILL.md`。

## 5. 恢复

```bash
git init Sesame-F && cd Sesame-F
git fetch /workspace/backup/Sesame-F-<日期>/Sesame-F-full.bundle main:main
git checkout main
git fetch /workspace/backup/Sesame-F-<日期>/Sesame-F-full.bundle refs/tags/v<版本>
git checkout FETCH_HEAD          # 取某个历史版本
```

直接 `git clone` bundle 可能因多上游同名 tag 冲突，单分支 fetch 最稳。
恢复后核对 `git rev-parse main` 是否等于备份时的 HEAD。

## 6. 校验

```bash
git bundle verify Sesame-F-full.bundle        # 应输出完整历史
cd releases-apks && sha256sum -c SHA256SUMS.txt
sha256sum -c Sesame-F-backup-<日期>.tar.gz.sha256
```
