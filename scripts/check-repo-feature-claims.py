#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 87 道闸门：**仓库级功能开关的对外宣称**必须与仓库真实状态一致。

📌 **为什么需要这道闸门**（2026-12-07 实测踩出来的真缺陷）：

   仓库级功能（Discussions / Wiki / Pages / Projects / Sponsors / Issues）有两个开关：
   - 仓库设置里那个复选框（`has_discussions` 等）
   - **用户可见文档里对这个状态的描述**

   本项目在 2026-11-28 **开启了 Discussions**，但 `CONTRIBUTING.md` 和 `docs/FAQ.md`
   里的这句话**一直留在原地**：

   ```
   > 📌 本仓库**没有开启 Discussions**（`has_discussions=false`）→ 旧的 `/discussions` 链接是 404 死链。
   ```

   → 而 README 顶部**同时**挂着 `💬 Discussions` 链接（**HTTP 200，真的能打开**）。

   → 于是同一份仓库里，README 说「有 Discussions」，CONTRIBUTING 说「没有 Discussions，是死链」。
   → **访客点 Discussions 能打开，点 CONTRIBUTING 又被告知这是死链** → 「这文档不可信」→ 掉头走。
   → 贡献者更惨：外部 PR #17 的作者正是**读了 CONTRIBUTING 之后**才决定要不要提 PR 的。

📌 **为什么第 82 道闸门 `check-doc-claim-counts.py` 拦不住**：

   它查的是**数量**（微服务数 / 闸门数 / 测试数）。
   「Discussions 有没有开」**不是一个数量**，是**一个布尔状态** → 它完全看不见。

📌 **判据（三条，都不依赖网络 → 不会 flaky）**：

| 断言 | 内容 |
|---|---|
| **A** | 文档里出现「**没有开启 Discussions**」/「**has_discussions=false**」这类**否定宣称** → 仓库真实状态若为「已开启」→ **报红** |
| **B** | 文档里出现「**has_discussions=**」这类**带值的断言** → 值必须与仓库真实状态一致 |
| **C** | 文档里出现「**已开启** Discussions」/「**Discussions 已启用**」这类**肯定宣称** → 仓库真实状态若为「未开启」→ **报红** |

📌 **真值来源必须是「真相来源文件」，不是散落在各文档里的口径**（规则 33）：

   → 新增 `docs/.repo-features` —— 一份**机器可读**的仓库级功能开关清单。
   → 它由 `scripts/sync-repo-features.py` 从 GitHub API **实拉**并更新；
     本闸门只读它做比对 → **判据不联网 → 本地和 CI 行为一致 → 不会 flaky**。
   → ⚠️ 与 `docs/.allowed-domains` / `docs/.disabled-endpoints` 同属「仓库级真相来源文件」
     → **仓库级功能增减之后必须回来更新它**。

📌 **为什么不在本闸门里直接联网查 GitHub API**（规则 99：宁可漏报不要误报）：

   - 匿名 API 只有 60 次/小时 → CI 上必然限流 → 误报
   - 本地跑和 CI 跑的结果可能不一致 → 「本地绿、CI 红」
   → 所以**联网那一步单独放在 `scripts/sync-repo-features.py`**，由人/CI 显式触发。

📌 **反向验证**（规则 40 / 75）：
   ① 把 `CONTRIBUTING.md` 改成「本仓库**没有开启 Discussions**」→ A 报红；
   ② 把 `docs/.repo-features` 里的 `discussions` 改成 `false` → B/C 报红；
   ③ 还原 → 必须 exit 0。

用法：
    python3 scripts/check-repo-feature-claims.py          # 巡检（有问题 → exit 1）
    python3 scripts/check-repo-feature-claims.py --verbose # 打印每处判定细节
"""

from __future__ import annotations

import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# ── 真相来源文件 ──────────────────────────────────────────────
FEATURES_FILE = os.path.join(REPO_ROOT, "docs", ".repo-features")

# 📌 **扫描范围 = 保护范围**（规则 156）：
#    根目录所有 `*.md` + `docs/*.md` —— 和第 67 道闸门 `check-doc-links.py` 保持一致，
#    因为**同一批文件**既可能被点开，也被同一个闸门族覆盖。
DOC_GLOBS = ["*.md", "docs/*.md"]

# ── 功能名 → 文档里可能出现的别名 ─────────────────────────────
#    📌 只认「Discussions」这一个功能 —— 它是本仓库唯一被文档断言过的开关。
#    （Wiki / Pages / Sponsors 目前文档里没有做状态宣称 → 不硬凑 → 规则 99）
FEATURE_ALIASES = ["Discussions"]

# ── A：否定宣称（「没有开启 Discussions」/「has_discussions=false」）──
#    📌 **只认贴着功能名的否定表述**，不泛扫「死链」「404」——
#       那两个字在 `docs/DEAD-ENDPOINTS.md` 这类文档里有完全正当的用法。
RE_NEGATIVE_CLAIM = re.compile(
    r"(?:没有|未|尚未|没)\s*(?:开启|启用|打开)\s*(?:了\s*)?"
    r"(?:GitHub\s*)?Discussions"
    r"|has_discussions\s*=\s*false",
    re.I,
)

# ── B：带值的断言（`has_discussions=false` / `has_discussions=true`）──
RE_VALUE_CLAIM = re.compile(
    r"has_discussions\s*=\s*(true|false)",
    re.I,
)

# ── C：肯定宣称（「Discussions 已启用」/「已开启 Discussions」）──
RE_POSITIVE_CLAIM = re.compile(
    r"(?:Discussions)\s*(?:已|已经)\s*(?:开启|启用|打开)"
    r"|(?:已|已经)?\s*(?:开启|启用|打开)\s*(?:了\s*)?(?:GitHub\s*)?Discussions",
    re.I,
)

# 📌 **历史引述豁免**（照抄第 82 道闸门 `check-doc-claim-counts.py` 的 `SNAPSHOT_MARKERS`）
#
#    🔴 **实测踩到的假阳性**（2026-12-08，本闸门第一次跑就红）：
#        `GROWTH-PLAN.md` 的「当前状态」段里有一行**引用旧文档原文**的证据：
#        ```
#          `CONTRIBUTING.md` 与 `docs/FAQ.md` 都写着「本仓库**没有开启 Discussions**（`has_discussions=false`）
#        ```
#        那句话**描述的是 2026-12-07 修复之前的状态** —— 它是**修复记录**，不是**当前状态宣称**。
#        → 第一版只按字面匹配 → 把这条**修复证据**判成了「谎报」→ **闸门自己把正确修复报红**。
#
#    ⚠️ **这是闸门类 bug 的典型形态**：不是判据太松，是**判据把「引述」当成了「宣称」**。
#    → 访客读 GROWTH-PLAN 看到的是「我们发现并修好了这个问题」，而闸门说「你在撒谎」→
#    → **修好之后反而更红** → 下一个人会直接把闸门删掉或放松 → 漏洞类永久失去守护。
#
#    ✅ 修法 = **带引号的引述**不算宣称（它在引用别人的话，不是在说自己）。
#    → 只豁免**引号内**的命中（`「…」` / `"…"` / `『…』`），不豁免整行
#    → 宁可漏报也不误报（规则 99）：引述里的状态词**大概率**是历史证据。
QUOTE_PAIRS = (("「", "」"), ("『", "』"), ('"', '"'))


def in_quote(text: str, pos: int) -> bool:
    """命中位置是否落在**引号内**（= 在引用别人的话，而不是在宣称自己的状态）。"""
    for lq, rq in QUOTE_PAIRS:
        start = text.rfind(lq, 0, pos)
        if start == -1:
            continue
        # 找这个左引号对应的右引号；命中位置在它之前 → 在引号内
        end = text.find(rq, start + len(lq))
        if end != -1 and start < pos < end:
            return True
        # 没闭合（引号写漏了）→ 保守起见**不豁免**（宁可误报也不漏报）
    return False


def read(path: str) -> str:
    with open(path, encoding="utf-8", errors="replace") as f:
        return f.read()


def parse_features(path: str) -> dict:
    """读 `docs/.repo-features` —— `key = value` 形式，值为 true/false。"""
    feats = {}
    if not os.path.exists(path):
        return feats
    for raw in read(path).split("\n"):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if "=" not in line:
            continue
        k, v = line.split("=", 1)
        k = k.strip().lower()
        # 📌 **必须先剥掉行尾注释** —— `sync-repo-features.py` 写出来的是
        #    `discussions = true  # GitHub Discussions 开关`
        #    → 不剥注释 → value = "true  # ..." → 永远不等于 "true" → **判据全瞎**
        #    （这正是「自己写的闸门自己先红一次」的典型：判据不能靠假设格式）
        v = v.split("#", 1)[0].strip().lower()
        if v in ("true", "false"):
            feats[k] = (v == "true")
    return feats


def line_of(text: str, pos: int) -> int:
    return text[:pos].count("\n") + 1


def context_of(text: str, pos: int) -> str:
    start = text.rfind("\n", 0, pos) + 1
    end = text.find("\n", pos)
    if end == -1:
        end = len(text)
    return text[start:end].strip()


def collect_docs():
    """收集用户可见文档（根目录 `*.md` + `docs/*.md`）。

    📌 **不能用 `str.startswith` 套 glob**（自己踩过）：
       `fn.startswith("*.md".replace("*", ""))` → `fn.startswith(".md")`
       → **一个文件都匹配不到** → 闸门「全绿」而实际一个文件都没扫
       → **真空绿**（规则 79）。
    → 这里按 glob 的语义拆成「目录 + 后缀」两部分来匹配。
    """
    docs = []
    for directory in ("", "docs"):
        target = os.path.join(REPO_ROOT, directory) if directory else REPO_ROOT
        if not os.path.isdir(target):
            continue
        for fn in sorted(os.listdir(target)):
            if not fn.endswith(".md"):
                continue
            rel = os.path.join(directory, fn) if directory else fn
            docs.append(rel)
    return docs


def main() -> int:
    verbose = "--verbose" in sys.argv

    feats = parse_features(FEATURES_FILE)
    if "discussions" not in feats:
        print("❌ 仓库级功能宣称闸门：真相来源文件缺失或缺项")
        print("   文件：docs/.repo-features")
        print("   缺的是：`discussions = true|false`")
        print("\n📌 **真相来源文件缺失 = 判据瞎了** —— 必须先补上它。")
        print("   ✅ 修法：运行 `python3 scripts/sync-repo-features.py` 实拉 GitHub API 生成。")
        return 1

    actual = feats["discussions"]
    actual_str = "true" if actual else "false"

    findings = []
    checked = {"A": 0, "B": 0, "C": 0}
    # 📌 **同一行可能被多条断言同时命中**（实测：`CONTRIBUTING.md:40` 一行里
    #    「没有开启 Discussions」和「has_discussions=false」同时出现 → 报红 3 次）
    #    → 一次缺陷只该报一次 → 否则读者以为有 3 个问题，其实就 1 个。
    seen = set()

    def add_finding(kind, rel, line, msg, ctx):
        key = (rel, line, kind)
        if key in seen:
            return
        seen.add(key)
        findings.append("[%s] `%s:%d` %s\n      原文：%s"
                        % (kind, rel, line, msg, ctx[:120]))

    for rel in collect_docs():
        path = os.path.join(REPO_ROOT, rel)
        if not os.path.exists(path):
            continue
        text = read(path)

        # ── A：否定宣称 ─────────────────────────────────────────
        for m in RE_NEGATIVE_CLAIM.finditer(text):
            ctx = context_of(text, m.start())
            if in_quote(text, m.start()):
                continue          # 📌 引述别人的话 → 不是本仓库的状态宣称
            checked["A"] += 1
            if actual:
                add_finding(
                    "A", rel, line_of(text, m.start()),
                    "说「Discussions **没有开启**」，但仓库**实际已开启**"
                    "（`has_discussions=true`） → **对外宣称与真实状态相反**",
                    ctx,
                )

        # ── B：带值断言 ─────────────────────────────────────────
        for m in RE_VALUE_CLAIM.finditer(text):
            claimed = m.group(1).lower() == "true"
            ctx = context_of(text, m.start())
            if in_quote(text, m.start()):
                continue          # 📌 引述别人的话 → 不是本仓库的状态宣称
            checked["B"] += 1
            if claimed != actual:
                add_finding(
                    "B", rel, line_of(text, m.start()),
                    "写 `has_discussions=%s`，但仓库**实际是** `has_discussions=%s`"
                    " → **宣称与真实状态相反**"
                    % (m.group(1).lower(), actual_str),
                    ctx,
                )

        # ── C：肯定宣称 ─────────────────────────────────────────
        for m in RE_POSITIVE_CLAIM.finditer(text):
            ctx = context_of(text, m.start())
            if in_quote(text, m.start()):
                continue          # 📌 引述别人的话 → 不是本仓库的状态宣称
            checked["C"] += 1
            if not actual:
                add_finding(
                    "C", rel, line_of(text, m.start()),
                    "说「Discussions **已开启**」，但仓库**实际未开启**"
                    "（`has_discussions=false`） → **对外宣称与真实状态相反**",
                    ctx,
                )

    if findings:
        print("❌ 仓库级功能宣称闸门：发现 %d 处问题\n" % len(findings))
        for f in findings:
            print("  " + f)
        print(
            "\n📌 **仓库级功能开关改了，文档里的状态描述不会自动跟着改**"
            "（规则 51 的老毛病：手写结论会静默过期）。\n"
            "   → 访客点 README 的 Discussions 能打开，点 CONTRIBUTING 又被告知是死链\n"
            "   → 「这文档不可信」→ 掉头走（漏斗流失）。\n"
            "✅ 修法：把文档里对**已开启**功能的否定描述删掉/改正，"
            "并跑 `python3 scripts/sync-repo-features.py` 刷新真相来源文件。"
        )
        return 1

    if verbose:
        print("  实际值：has_discussions=%s（来自 docs/.repo-features）" % actual_str)
    print("✅ 仓库级功能宣称：%d 处否定宣称 / %d 处带值断言 / %d 处肯定宣称 均与仓库一致"
          % (checked["A"], checked["B"], checked["C"]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
