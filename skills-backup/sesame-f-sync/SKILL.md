---
name: sesame-f-sync
description: Syncs fixes and optimizations from Sesame-F upstream forks into this repo via file-level three-way merge, enforces the no-new-features rule, advances the sync baseline, and validates with compile plus unit tests. Invoke when merging an upstream fork's changes, checking upstream divergence, or updating upstream-sync/sync-state.json.
---

# Sesame-F 上游同步（重建版）

> 重建版：原文已丢失，本文件依据 `docs/上游同步.md`、`upstream-sync/` 脚本重写。

仓库：`/workspace/Sesame-F`。基线文件：`upstream-sync/sync-state.json`。

## 0. 四条硬规则（优先于任何脚本行为）

1. **只取修复与优化，不合并上游新增功能。** 上游新模型、新配置项、新页面一律不合；
   唯一例外是作者明确授权的内容（目前仅授权：快捷入口地址）。
2. **先判断是否反向同步。** 同一能力本仓库落地早于上游提交时间 → 不合并，只推进基线：
   `git log -S "<字段或方法名>" --date=short` 对比上游提交日期。
3. **禁止整仓 `git merge`。** 一律走 `sync_upstream.py` 的文件级三方合并；
   `remote-voltx` 是独立 root fork（包名 `voltx.next`），永不整仓合并。
4. **构建成功才推进 `sync-state.json`**，并与源码一起提交；失败时源码保留、基线不动。

### 新功能固定顺序：先闸门守卫，后四档开关

作者明确授权合入新功能时，先把每个新增 RPC / 裸 HTTP / 登录、上线、回流与动作上报出口接入对应中央闸门、轮内守卫、结果分级、节拍和按账号业务日预算；再逐项确认 `PerformanceMode` 四档对这些底层机制生效，默认档不放宽。最后构建与相关单测通过后推进基线。不得先放宽执行强度再补门控。

## 0.5 合并后必做：本地守门扫描（不依赖记忆）

本机有一套不上库的守门工具：`tools/local-guard` 是软链，指向 `/workspace/.local-guard`，
已在 `.git/info/exclude` 里隐藏，`git status` 与 `git add -A` 都看不到，也不会被推送。

**任何一次把外部代码落进工作区之后**（`sync-upstream.sh` 落盘、手动 cherry-pick、合入别人的 PR），
先回答“这次到底引入了什么”：

```bash
python3 tools/local-guard/guard_scan.py --base <落盘前的提交或基线 sha>
```

判读口径：

- 高危项（不可见字符、同形字、`Runtime.exec` / `ProcessBuilder`、动态加载、构建脚本远程
  `apply from`、未知仓库、动态版本与 `SNAPSHOT`、新增二进制）必须逐条回看到源码与构建脚本；
  解释不清就整段回退，不允许“先合了再构建看看”。
- 留意项（外网地址、Base64 解码、`setAccessible`、网络通道、反射密集）按改动语义确认，
  通常可接受，但要能说出用途。
- 工具本身报错或缺失时先修工具，不要绕过。

工具被 `git clean` 清掉、或换到新 clone 时恢复：

```bash
bash /workspace/.local-guard/install.sh
```

恢复脚本会重建软链、补写 exclude、重装 pre-commit / pre-push 钩子。

## 1. Remote 对应

| Remote | 上游 |
| --- | --- |
| `remote-m` | https://github.com/aw1y2z/Sesame-M.git |
| `remote-byff` | https://github.com/byff/Sesame-M.git |
| `remote-xu` | https://github.com/yu1989324402/Xu.git |
| `remote-gr` | https://github.com/Dragon813/Sesame-GR.git |
| `remote-lovesky` | https://github.com/Loveskyfullmoon/Sesame-Lovesky.git |
| `remote-voltx` | https://github.com/aakk007/VoltX-Next.git（只人工核对，不合并） |

脚本会校正 remote 地址；只拉分支、不拉 tags（多个仓库共用 `v2.0.2` 等同名标签会互相覆盖）。

## 2. 执行流程

```bash
cd /workspace/Sesame-F
git status --porcelain            # 必须为空，含未跟踪文件

upstream-sync/sync-upstream.sh all --dry-run --no-build   # 先看计划/报告
upstream-sync/sync-upstream.sh remote-gr                  # 单上游 + 自动构建
upstream-sync/sync-upstream.sh all                        # 多上游统一构建
```

规则要点：

- 自动识别上游包名并归一到本仓库；旧 Xposed 导入改走 `XHelpers` / `util.compat`。
- `entity/` 可直接采用上游；`model/`、`hook/` 保留本地修改并三方合并。
- `ui/`、Kotlin、Manifest、资源、构建脚本不自动覆盖，差异只进报告。
- 日志写法等价冲突（本地 `Log.err` vs 上游 `Log.error` + `printStackTrace`）自动消解，保留本地写法。
- 默认有冲突即中止且不写工作区；无冲突才落盘并构建。
- 脚本**不自动** commit / push / 发版。

## 3. 冲突处理

```bash
upstream-sync/sync-upstream.sh remote-gr --write-conflicts   # 写入带标记的候选，不构建、不推进基线
upstream-sync/sync-upstream.sh remote-gr --conflict=ours     # 保留本地
upstream-sync/sync-upstream.sh remote-gr --conflict=theirs   # 采用上游
```

报告位置（已被 `.gitignore` 排除）：

```text
upstream-sync/reports/<时间>-sync.md
upstream-sync/reports/<时间>-conflicts/
```

处理完标记后自行构建，再手动更新基线。`--conflict=*` 只能用于已复核的差异，不能当跳过手段。

## 4. 基线

```bash
upstream-sync/sync-upstream.sh remote-gr --init   # 新上游首次记录，只记当前提交，不搬历史
```

已有基线不会被 `--init` 覆盖。基线必须与源码同一次提交推送。

## 5. 验收

```bash
python3 upstream-sync/normalize_package.py --check
git diff --check
JAVA_HOME=/root/.local/share/mise/installs/java/17.0.20+101 PATH=$JAVA_HOME/bin:$PATH \
ANDROID_HOME=/workspace/.android-sdk ANDROID_SDK_ROOT=/workspace/.android-sdk \
GRADLE_USER_HOME=/workspace/.gradle-home \
./gradlew --offline :app:compileNormalDebugKotlin :app:compileNormalDebugJavaWithJavac \
  :app:testNormalDebugUnitTest --console=plain --max-workers=1 \
  -Dorg.gradle.jvmargs='-Xmx1536M -XX:MaxMetaspaceSize=512M'
```

编译与单测通过后仍需人工核对：模块注册、Hook 接线、配置默认值、真机功能。
确认无误再提交（格式 `<type>(<scope>): <中文简述>`），审核通过才 push。

## 6. 更新说明归属

上游带来的内容只写进 `changelog/vX.Y.Z.md` 的 `### 合并` 段，
每条一个上游、带仓库链接；不得重复写进「新增/优化/修复」。
每个上游条目末尾必须像致谢 PR 作者一样致谢上游作者，例如
`- 合并 [aw1y2z/Sesame-M](https://github.com/aw1y2z/Sesame-M)：…（感谢 @aw1y2z）`；
只写仓库不署名视为不合规。本次同步没有净新增内容时，整段省略。
