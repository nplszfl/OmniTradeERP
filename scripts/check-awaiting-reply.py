#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 94 道闸门：**「谁在等回复」的判据必须是对的，且快照必须自洽**（离线判据）。

📌 **为什么需要这道闸门**（2026-12-23 Day 18 实测，Day 19 未做，本轮 Day 20 定型）：

    `GROWTH-PLAN.md` 里那句「15 个 issue 全部有维护者回复」用的是**错判据**：

    | 判据 | 含义 | 「维护者回过两次、访客又追问第三次」的结果 |
    |---|---|---|
    | ❌ 错 | 「维护者**有没有回过**这个 issue」 | 判成**已回复** |
    | ✅ 对 | 「**最后一条评论**是不是访客的」 | 判成**未回复**（= 访客在等） |

    **实测后果**：issue #6 的最后一条是访客 `0911-yc` 2026-07-17 的追问，
    **等了 5 个月没人接**，而计划里写着「全部已回复」——
    **判据错，不是执行漏**。

    📌 **为什么「写对一次」不够**：Day 18 记下这个缺陷、Day 19 用正判据重扫了一遍
    （结论：今天没有访客在等），**但两道闸门都没写** —— 因为判据「还没定型」。
    → 「今天恰好没有人在等」**不能**证明「下一次有人追问时不会漏」。
    → 这道闸门把**判据本身**锁进仓库：`sync-awaiting-reply.py` 一旦退回错判据，
      快照里的 `awaiting` 就会与闸门算出的不一致 → **报红**。

📌 **判据（四条，全部不联网）**：

| 断言 | 内容 |
|---|---|
| **A** | `docs/.awaiting-reply` 必须存在且**非空** → 否则**报红**（规则 79：判据瞎了不能静默绿） |
| **B** | `maintainers` 必须**存在且非空** → 空名单会让**所有人**（含访客的追问）都被判成「已回复」= 假绿 |
| **C** | 每条登记项的 `awaiting` 必须**等于闸门按正判据重算的结果** → 锁死判据本身 |
| **D** | 每条登记项的格式必须完整（`author` / `last_author` / `comments` / `awaiting` 都不能缺） |

    📌 **C 是这道闸门的核心**：它不是「信快照」，而是**用快照里的原始事实
    （`last_author` + `maintainers`）重新推一遍 `awaiting`**。
    → 有人把 `sync-awaiting-reply.py` 改回错判据、或手改快照里的 `awaiting`，
      C 立刻红。

📌 **为什么不做「快照过期」断言**（⚠️ 这是一条**刻意放弃**的判据）：

    本能反应是「`synced_at` 超过 N 天就报红」—— **那是时间炸弹**：
    没人改任何代码，CI 也会在某天开始红；而且**没人能通过改代码修好它**
    （只能靠有人去跑同步脚本）→ 这类红灯会被当成噪音，然后闸门被删掉。
    📌 本仓库已有同类教训：第 84 道闸门 `check-calendar-anchored-test.py`
      就是「按日历锚定」的测试 —— 每年 29 天必红，白天自己又好了。
    → **过期只打印 ℹ️ 提示，绝不影响退出码**（规则 99：宁可漏报不要误报）。

📌 **已知能力边界（如实写，不假装全覆盖）**：

    1. **快照是人工刷新的**（要跑 `sync-awaiting-reply.py --write`）——
       判据不联网（规则 99）。它守得住「快照与判据自洽」，
       **守不住「快照本身已经过期」**（见上，为什么刻意不判）。
    2. **「谁算维护者」由快照的 `maintainers` 决定** —— 闸门只认这份名单，
       无法分辨「某个协作者其实不该算维护者」。
    3. **无评论的目标按 `author` 兜底** → 若维护者用小号发了 issue 再没回过，
       会被判成「不在等」（漏报）。这是判据的固有边界，不是 bug。
    4. 快照只含 **open** 的 issue / PR / Discussions —— 已关闭的不管
       （关闭 = 不需要回复）。

📌 **反向验证**（规则 40 / 75）：见脚本 `--self-test`，7 个形状全绿才算通过。

用法：
    python3 scripts/check-awaiting-reply.py            # 巡检（有问题 → exit 1）
    python3 scripts/check-awaiting-reply.py --verbose  # 打印明细 + 过期提示
    python3 scripts/check-awaiting-reply.py --self-test # 自检（注入缺陷必须变红）
"""

from __future__ import annotations

import datetime
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SNAPSHOT = os.path.join(REPO_ROOT, "docs", ".awaiting-reply")

# 登记项格式：
#   issue/6 | author = 0911-yc | last_author = nplszfl | last_at = 2026-12-23 | comments = 4 | awaiting = no
ENTRY_RE = re.compile(
    r"^(?P<surface>(?:issue|pr|discussion)/\d+)\s*\|\s*"
    r"author\s*=\s*(?P<author>\S+)\s*\|\s*"
    r"last_author\s*=\s*(?P<last_author>\S+)\s*\|\s*"
    r"last_at\s*=\s*(?P<last_at>\S+)\s*\|\s*"
    r"comments\s*=\s*(?P<comments>\d+)\s*\|\s*"
    r"awaiting\s*=\s*(?P<awaiting>yes|no)\s*$"
)

# 登记项**必须**含有的字段（断言 D：缺任何一项 → 判据无法重算 → 报红）
REQUIRED_FIELDS = ("author", "last_author", "comments", "awaiting")

# 📌 过期提示阈值（**只提示，不报红** —— 见 docstring「为什么不做新鲜度断言」）
STALE_DAYS = 7


def read(path: str) -> str:
    with open(path, encoding="utf-8", errors="replace") as f:
        return f.read()


def parse(text: str):
    """解析快照 → (maintainers, synced_at, entries, findings)。"""
    maintainers = None
    synced_at = None
    entries = []
    findings = []

    for lineno, raw in enumerate(text.split("\n"), start=1):
        line = raw.split("#", 1)[0].strip()
        if not line:
            continue

        if line.lower().startswith("maintainers"):
            if "=" not in line:
                findings.append("[格式] `%s:%d` 的 `maintainers` 行解析不了：`%s`"
                                % (os.path.relpath(SNAPSHOT, REPO_ROOT), lineno, raw.strip()))
                continue
            val = line.split("=", 1)[1].strip()
            maintainers = set(x.strip() for x in val.split(",") if x.strip())
            continue

        if line.lower().startswith("synced_at"):
            if "=" not in line:
                findings.append("[格式] `%s:%d` 的 `synced_at` 行解析不了：`%s`"
                                % (os.path.relpath(SNAPSHOT, REPO_ROOT), lineno, raw.strip()))
                continue
            synced_at = line.split("=", 1)[1].strip()
            continue

        m = ENTRY_RE.match(line)
        if not m:
            findings.append(
                "[格式] `docs/.awaiting-reply:%d` 解析不了这一行：`%s`\n"
                "        期望：`<issue|pr|discussion>/<N> | author = X | last_author = X|- "
                "| last_at = YYYY-MM-DD|- | comments = N | awaiting = yes|no`"
                % (lineno, raw.strip())
            )
            continue

        entry = {k: m.group(k) for k in ("surface", "author", "last_author",
                                         "last_at", "comments", "awaiting")}
        entry["lineno"] = lineno
        entries.append(entry)

    return maintainers, synced_at, entries, findings


def expected_awaiting(entry: dict, maintainers: set) -> bool:
    """**正判据**：最后一条评论是不是访客的（无评论 → 按发帖人兜底）。

    📌 **必须与 `sync-awaiting-reply.py` 的 `classify()` 同口径** ——
       闸门的作用就是**独立重算一遍**，两处判据不一致就红。
    """
    last_author = entry["last_author"]
    if last_author and last_author != "-":
        return last_author not in maintainers
    author = entry["author"]
    if author == "-":
        return False
    return author not in maintainers


def check(verbose: bool = False) -> int:
    rel = os.path.relpath(SNAPSHOT, REPO_ROOT)

    # ── A：快照必须存在且非空 ──────────────────────────────────
    if not os.path.exists(SNAPSHOT):
        print("❌ 「谁在等回复」闸门：缺少真相来源 `%s`" % rel)
        print("   → 没有快照时本闸门**无法校验任何东西**，默认报红以免假装在守（规则 79）。")
        print("   → 修法：`python3 scripts/sync-awaiting-reply.py --write`")
        return 1
    text = read(SNAPSHOT)
    if not text.strip():
        print("❌ 「谁在等回复」闸门：`%s` 是**空文件** → 判据瞎了（规则 79）" % rel)
        print("   → 修法：`python3 scripts/sync-awaiting-reply.py --write`")
        return 1

    maintainers, synced_at, entries, findings = parse(text)

    # ── B：maintainers 必须存在且非空 ──────────────────────────
    if maintainers is None:
        findings.append(
            "[B] `%s` **没有 `maintainers` 行** → 判据不知道谁是维护者\n"
            "        ✅ 修法：`python3 scripts/sync-awaiting-reply.py --write`" % rel
        )
    elif not maintainers:
        findings.append(
            "[B] `%s` 的 `maintainers` 是**空的** → **所有访客的追问都会被判成「已回复」**\n"
            "        （这是假绿，不是保守）→ ✅ 修法：重跑 sync 脚本实拉协作者名单" % rel
        )

    # ── C / D：逐条重算 ───────────────────────────────────────
    checked = 0
    waiting = []
    for e in entries:
        missing = [f for f in REQUIRED_FIELDS if not e.get(f)]
        if missing:
            findings.append(
                "[D] `docs/.awaiting-reply:%d`（`%s`）缺字段：%s → 判据无法重算"
                % (e["lineno"], e["surface"], ", ".join(missing))
            )
            continue

        if maintainers is None:
            continue  # B 已经报过红，不叠加噪声

        checked += 1
        want = "yes" if expected_awaiting(e, maintainers) else "no"
        if e["awaiting"] != want:
            findings.append(
                "[C] `docs/.awaiting-reply:%d`（`%s`）写 `awaiting = %s`，"
                "但按**正判据**重算是 **%s**\n"
                "        事实：last_author = `%s` / author = `%s` / maintainers = %s\n"
                "        → **判据被改坏了，或快照被手改过** —— "
                "正判据是「最后一条是不是访客的」，不是「维护者有没有回过」。"
                % (e["lineno"], e["surface"], e["awaiting"], want,
                   e["last_author"], e["author"],
                   ", ".join(sorted(maintainers)))
            )
        if want == "yes":
            waiting.append(e)

    if findings:
        print("❌ 「谁在等回复」闸门：发现 %d 处问题\n" % len(findings))
        for f in findings:
            print("  " + f)
        print(
            "\n📌 **这道闸门守的是「判据本身」，不是「今天有没有人在等」** ——\n"
            "   Day 18 的错判据（「维护者有没有回过」）把 #6 的 5 个月等待判成「已回复」。\n"
            "   → 修法：改对 `sync-awaiting-reply.py` 的判据后重跑 `--write`；\n"
            "   → 若是快照被手改，直接 `python3 scripts/sync-awaiting-reply.py --write` 重生成。"
        )
        return 1

    if verbose:
        print("  maintainers = %s" % ", ".join(sorted(maintainers or [])))
        print("  synced_at   = %s" % (synced_at or "（未登记）"))
        print("  登记项 %d 条，重算 %d 条" % (len(entries), checked))
        for e in waiting:
            print("  🔴 有人在等：%-16s 最后一条=%s@%s  %s"
                  % (e["surface"], e["last_author"] or "（无评论，发帖人 %s）" % e["author"],
                     e["last_at"], e.get("title", "")))

    # ℹ️ 过期**只提示**（见 docstring：按日期判红 = 时间炸弹）
    if synced_at:
        try:
            d = datetime.date.fromisoformat(synced_at)
            age = (datetime.date.today() - d).days
            if age > STALE_DAYS:
                print("ℹ️ 快照已 %d 天没刷新（`synced_at = %s`）—— "
                      "**这只是提示，不报红**（按日期判红 = 没人改代码 CI 也会红）。\n"
                      "   → 有新 issue / PR / Discussion 或新评论后请跑："
                      "`python3 scripts/sync-awaiting-reply.py --write`" % (age, synced_at))
        except ValueError:
            print("ℹ️ `synced_at = %s` 不是 YYYY-MM-DD，无法算过期天数（仅提示，不报红）" % synced_at)

    print("✅ 「谁在等回复」：%d 条登记项的 awaiting 均与正判据一致"
          "（当前 %d 个目标有人在等回复）" % (checked, len(waiting)))
    return 0


# ══════════════════════════════════════════════════════════════════════
# 自检（--self-test）：注入缺陷必须变红，合法变体必须绿
# ══════════════════════════════════════════════════════════════════════

def _self_test() -> int:
    """7 个形状：3 个必须红、4 个必须绿（含「排除规则不是空洞的」）。

    📌 **自检必须真的写出文件再跑 `check()`** —— 只测 `expected_awaiting()` 这样的
       纯函数**证明不了**「闸门真的会红」（规则 79：假绿比没有闸门更糟）。
    """
    import tempfile

    header = "maintainers = nplszfl\nsynced_at = 2026-12-24\n"
    good_entry = ("issue/6 | author = 0911-yc | last_author = nplszfl | "
                  "last_at = 2026-12-23 | comments = 4 | awaiting = no\n")

    cases = [
        # (名称, 快照内容, 期望退出码, 期望输出里必须出现的标记)
        ("① 正常快照", header + good_entry, 0, "均与正判据一致"),
        ("② 错判据：访客追问却写 awaiting=no", header +
         "issue/6 | author = 0911-yc | last_author = 0911-yc | "
         "last_at = 2026-07-17 | comments = 4 | awaiting = no\n", 1, "[C]"),
        ("③ maintainers 为空（假绿形状）", "maintainers = \nsynced_at = 2026-12-24\n" + good_entry,
         1, "[B]"),
        ("④ 快照文件为空", "", 1, "空文件"),
        ("⑤ 缺 maintainers 行", "synced_at = 2026-12-24\n" + good_entry, 1, "[B]"),
        ("⑥ 格式坏行", header + "issue/6 | author = x | awaiting = no\n", 1, "[格式]"),
        ("⑦ 访客在等（合法，awaiting=yes）", header +
         "issue/7 | author = heyMarte | last_author = heyMarte | "
         "last_at = 2026-12-24 | comments = 1 | awaiting = yes\n", 0, "均与正判据一致"),
    ]

    backup = None
    if os.path.exists(SNAPSHOT):
        with open(SNAPSHOT, encoding="utf-8") as f:
            backup = f.read()

    failed = []
    try:
        for name, content, want_rc, want_marker in cases:
            with open(SNAPSHOT, "w", encoding="utf-8") as f:
                f.write(content)
            import io
            import contextlib
            buf = io.StringIO()
            with contextlib.redirect_stdout(buf):
                rc = check(verbose=False)
            out = buf.getvalue()
            # 📌 **必须断言「注入的那个缺陷自己被报了」**，不能只看 rc
            #    （否则「红是因为别的原因」也会被算成通过 —— 规则 40/75 的教训）
            ok_rc = (rc == want_rc)
            ok_marker = (want_marker in out)
            status = "PASS" if (ok_rc and ok_marker) else "FAIL"
            if not (ok_rc and ok_marker):
                failed.append((name, want_rc, rc, want_marker, ok_marker))
            print("  [%s] %-36s rc=%d(want %d) marker=%s"
                  % (status, name, rc, want_rc, "ok" if ok_marker else "MISSING"))
    finally:
        if backup is not None:
            with open(SNAPSHOT, "w", encoding="utf-8") as f:
                f.write(backup)
        elif os.path.exists(SNAPSHOT):
            os.remove(SNAPSHOT)

    if failed:
        print("\n❌ 自检失败 %d 项：" % len(failed))
        for name, want_rc, rc, marker, ok_marker in failed:
            print("   %s → rc=%d(want %d) marker=%s" % (name, rc, want_rc, "ok" if ok_marker else "MISSING"))
        return 1
    print("\n✅ 自检 %d/%d 通过（含 3 个必须红 + 4 个必须绿）" % (len(cases), len(cases)))
    return 0


def main() -> int:
    if "--self-test" in sys.argv:
        return _self_test()
    return check(verbose="--verbose" in sys.argv)


if __name__ == "__main__":
    sys.exit(main())
