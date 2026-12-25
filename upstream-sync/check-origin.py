#!/usr/bin/env python3
"""核对上游提交是否本来就是从本仓库同步出去的（反向回流），避免把自家的功能又合并回来。

用法：
    python3 upstream-sync/check-origin.py remote-byff
    python3 upstream-sync/check-origin.py all --limit 30
    python3 upstream-sync/check-origin.py remote-byff --ref 73ca830a --verbose

判定方式：
    1. 取该上游「基线 → HEAD」区间内的提交（基线来自 upstream-sync/sync-state.json）；
    2. 从每个提交新增的代码行里抽出关键标识（方法名/字段名/配置键/中文文案）；
    3. 对每个标识用 `git log -S` 在本仓库自己的历史里查最早出现时间；
    4. 本仓库更早 → 该标识属于「本地先有」（反向回流）；本仓库没有 → 上游新增。

输出：
    upstream-sync/reports/<时间>-origin.md，并在终端打印每个提交的结论与建议。
    只读脚本：不改工作区、不写 sync-state、不提交。
"""

import argparse
import json
import re
import subprocess
import sys
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
STATE_FILE = ROOT / "upstream-sync" / "sync-state.json"
REPORT_DIR = ROOT / "upstream-sync" / "reports"

# 太通用、查了也没意义的标识（含语言关键字与常见类型名，否则 public/static 这类会占满名额）
TOKEN_BLACKLIST = {
    "public", "private", "protected", "static", "final", "synchronized", "abstract",
    "class", "interface", "enum", "extends", "implements", "void", "boolean", "double",
    "float", "long", "short", "byte", "char", "throwable", "exception", "override",
    "import", "package", "return", "while", "for", "else", "catch", "try",
    "result", "data", "value", "values", "string", "object", "jsonobject", "jsonarray",
    "success", "message", "error", "content", "params", "config", "name", "type",
    "true", "false", "null", "this", "super", "new", "size", "length", "window",
    "equals", "hashcode", "tostring", "getvalue", "setvalue", "getname", "setname",
    "builder", "append", "put", "get", "add", "remove", "clear", "load", "save",
}

# 方法名、字段名、常量名
RE_IDENT = re.compile(r"\b([A-Za-z_][A-Za-z0-9_]{5,48})\b")
# 配置键 / 文案（双引号内 4~40 字）
RE_QUOTED = re.compile(r'"([^"\\]{4,40})"')
# 明显是框架/语言层的标识，不必逐个查
RE_SKIP_PREFIX = ("android", "java", "kotlin", "androidx", "org.json", "com.", "io.github.byff")


def run(cmd, check=False):
    proc = subprocess.run(cmd, cwd=str(ROOT), capture_output=True, text=True)
    if check and proc.returncode != 0:
        sys.stderr.write(proc.stderr or "")
        raise SystemExit(proc.returncode)
    return proc.stdout


def load_state():
    if not STATE_FILE.exists():
        return {}
    try:
        data = json.loads(STATE_FILE.read_text(encoding="utf-8"))
    except Exception as exc:  # noqa: BLE001 - 状态文件损坏时按空处理
        sys.stderr.write("读取 sync-state.json 失败: %s\n" % exc)
        return {}
    # 兼容两种写法：{"remotes": {...}} / {"upstreams": {...}} / 顶层直接是 remote 名
    for key in ("remotes", "upstreams"):
        if isinstance(data.get(key), dict):
            return data[key]
    return data if all(isinstance(v, dict) for v in data.values()) else {}


def resolve_ref(remote, ref):
    if ref:
        return ref
    for candidate in (remote, "%s/main" % remote, "%s/master" % remote):
        proc = subprocess.run(
            ["git", "rev-parse", "--verify", "--quiet", candidate],
            cwd=str(ROOT), capture_output=True, text=True)
        if proc.returncode == 0:
            return candidate
    raise SystemExit("找不到上游 ref: %s（先跑一次 sync-upstream.sh 的 fetch）" % remote)


def upstream_commits(base, ref, limit):
    spec = "%s..%s" % (base, ref) if base else ref
    out = run(["git", "log", "--reverse", "--format=%H%x1f%at%x1f%s", spec])
    commits = []
    for line in out.splitlines():
        parts = line.split("\x1f")
        if len(parts) != 3:
            continue
        commits.append({"sha": parts[0], "ts": int(parts[1]), "subject": parts[2]})
    return commits[-limit:] if limit > 0 else commits


def added_lines(sha):
    """该提交在 app/src 下新增的代码行（去掉 +++ 头、diff 元信息与空行）。"""
    out = run(["git", "show", "--unified=0", "--no-color", "--format=", sha, "--", "app/src"])
    lines = []
    for line in out.splitlines():
        if line.startswith("+") and not line.startswith("+++"):
            body = line[1:].strip()
            if body:
                lines.append(body)
    return lines


def extract_tokens(lines, max_tokens):
    """按出现顺序抽结构标识：配置键/标识符优先，其次方法名与字段名。

    中文文案不参与判定：同一个功能两边措辞几乎不会一样，拿它当依据只会把
    「本地先有」误判成「上游新增」（例如锁定时间段两边文案完全不同）。
    """
    tokens = []
    seen = set()

    def push(token):
        low = token.lower()
        if token in seen or low in TOKEN_BLACKLIST:
            return
        if len(token) < 4 or token.startswith(RE_SKIP_PREFIX):
            return
        seen.add(token)
        tokens.append(token)

    for line in lines:
        for quoted in RE_QUOTED.findall(line):
            # 只保留英文标识符风格的配置键（accountSwitchLockWindow / orchard::xxx 这类）
            if re.fullmatch(r"[A-Za-z][A-Za-z0-9_:.\-]*", quoted):
                push(quoted)
        for ident in RE_IDENT.findall(line):
            push(ident)
    return tokens[:max_tokens]


def first_seen_in_local(token, cache):
    """本仓库自己的历史里，该标识最早出现在什么时候（秒级时间戳）。

    注意不能带 `-1`：它与 `--reverse` 组合会返回空结果，必须整段倒序输出后取第一行。
    """
    if token in cache:
        return cache[token]
    out = run(["git", "log", "-S", token, "--reverse", "--no-merges",
               "--format=%at", "--", "app/src"])
    stamp = None
    for line in out.splitlines():
        line = line.strip()
        if line:
            try:
                stamp = int(line)
            except ValueError:
                stamp = None
            break
    cache[token] = stamp
    return stamp


def exists_in_local(token, cache):
    """本仓库当前代码里是否已经有这个标识（配置键/字段名基本同名，比文案可靠）。"""
    key = "exists::" + token
    if key in cache:
        return cache[key]
    proc = subprocess.run(["git", "grep", "-q", "--fixed-strings", "-e", token, "--", "app/src"],
                          cwd=str(ROOT), capture_output=True, text=True)
    cache[key] = proc.returncode == 0
    return cache[key]


def fmt_ts(ts):
    return datetime.fromtimestamp(ts).strftime("%Y-%m-%d %H:%M")


def judge(commit, max_tokens, cache):
    tokens = extract_tokens(added_lines(commit["sha"]), max_tokens)
    local_first = []
    upstream_only = []
    for token in tokens:
        stamp = first_seen_in_local(token, cache)
        if stamp is not None and stamp < commit["ts"] and exists_in_local(token, cache):
            local_first.append((token, stamp))
        else:
            upstream_only.append((token, stamp))
    total = len(tokens)
    ratio = (len(local_first) / total) if total else 0.0
    if total == 0:
        verdict = "无需核对（该提交没有可识别的代码标识，多为文档或资源）"
    elif ratio >= 0.6:
        verdict = "本地先有：多数标识本仓库更早就已存在，属反向回流，不建议合并"
    elif ratio <= 0.2:
        verdict = "上游领先：标识在本仓库不存在或出现更晚，可以合并"
    else:
        verdict = "部分重叠：既有本地先有的标识，也有上游独有内容，需逐处人工确认"
    return {
        "tokens": tokens,
        "local_first": local_first,
        "upstream_only": upstream_only,
        "ratio": ratio,
        "verdict": verdict,
    }


def write_report(rows, args):
    REPORT_DIR.mkdir(parents=True, exist_ok=True)
    stamp = datetime.now().strftime("%Y%m%d-%H%M%S")
    path = REPORT_DIR / ("%s-origin.md" % stamp)
    lines = ["# 上游来源核对", "",
             "- 时间：%s" % datetime.now().strftime("%Y-%m-%dT%H:%M:%S%z"),
             "- 范围：%s" % (args.remote if args.remote != "all" else "all"),
             "- 判据：本仓库更早出现且当前仍存在 → 本地先有；否则视为上游内容", ""]
    for row in rows:
        lines.append("## %s `%s` %s" % (row["remote"], row["sha"][:8], row["subject"]))
        lines.append("")
        lines.append("- 上游提交时间：%s" % fmt_ts(row["ts"]))
        lines.append("- 结论：**%s**（本地先有 %d / 共 %d 个标识）"
                     % (row["verdict"], len(row["local_first"]), len(row["tokens"])))
        if row["local_first"]:
            lines.append("- 本地先有的标识：")
            for token, stamp in row["local_first"]:
                lines.append("  - `%s` → 本仓库 %s" % (token, fmt_ts(stamp)))
        if row["upstream_only"]:
            lines.append("- 上游独有/更晚的标识：")
            for token, stamp in row["upstream_only"]:
                when = fmt_ts(stamp) if stamp else "本仓库没有"
                lines.append("  - `%s` → %s" % (token, when))
        lines.append("")
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")
    return path


def main():
    parser = argparse.ArgumentParser(description="核对上游提交是否同步自本仓库")
    parser.add_argument("remote", help="上游名（如 remote-byff）或 all")
    parser.add_argument("--ref", help="上游 ref，默认 remote 自己的默认分支")
    parser.add_argument("--base", help="覆盖基线 commit（默认取 sync-state.json 里的记录，便于复测）")
    parser.add_argument("--limit", type=int, default=20, help="最多检查多少个提交（默认 20，0 表示不限）")
    parser.add_argument("--max-tokens", type=int, default=6, help="每个提交最多查几个标识（默认 6）")
    parser.add_argument("--verbose", action="store_true", help="打印每个标识的判定明细")
    parser.add_argument("--strict", action="store_true",
                        help="存在「本地先有」的提交时以退出码 1 结束，便于 CI/脚本拦住重复合并")
    args = parser.parse_args()

    state = load_state()
    remotes = [args.remote] if args.remote != "all" else sorted(state.keys())
    if args.remote != "all" and args.remote not in state:
        sys.stderr.write("提示：sync-state.json 里没有 %s 的基线，将检查它全部提交\n" % args.remote)

    rows = []
    cache = {}
    for remote in remotes:
        base = args.base or (state.get(remote) or {}).get("commit")
        ref = resolve_ref(remote, args.ref if args.remote != "all" else None)
        commits = upstream_commits(base, ref, args.limit)
        if not commits:
            print("%s：基线之后没有新提交（%s → %s）" % (remote, (base or "无")[:8], ref))
            continue
        print("%s：%s → %s，共 %d 个提交" % (remote, (base or "无")[:8], ref, len(commits)))
        for commit in commits:
            result = judge(commit, args.max_tokens, cache)
            result.update({"remote": remote, "sha": commit["sha"],
                           "ts": commit["ts"], "subject": commit["subject"]})
            rows.append(result)
            print("  %s %s → %s" % (commit["sha"][:8], commit["subject"][:48], result["verdict"]))
            if args.verbose:
                for token, stamp in result["local_first"]:
                    print("      本地先有: %s (%s)" % (token, fmt_ts(stamp)))
                for token, stamp in result["upstream_only"]:
                    print("      上游独有: %s (%s)" % (token, fmt_ts(stamp) if stamp else "无"))

    if not rows:
        print("没有需要核对的提交。")
        return 0
    path = write_report(rows, args)
    reverse = [r for r in rows if r["verdict"].startswith("本地先有")]
    mixed = [r for r in rows if r["verdict"].startswith("部分重叠")]
    fresh = [r for r in rows if r["verdict"].startswith("上游领先")]
    skipped = [r for r in rows if r["verdict"].startswith("无需核对")]
    print("\n汇总：本地先有 %d 个，部分重叠 %d 个，上游领先 %d 个，无需核对 %d 个"
          % (len(reverse), len(mixed), len(fresh), len(skipped)))
    print("报告：%s" % path.relative_to(ROOT))
    if reverse:
        print("建议：跳过这些提交，只推进 upstream-sync/sync-state.json 基线。")
        if args.strict:
            return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
