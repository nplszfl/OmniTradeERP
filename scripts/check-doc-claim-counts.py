#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 82 道闸门：README 里对外宣称的**数量**必须与仓库事实一致。

📌 **为什么需要这道闸门**（2026-11-29 实测踩出来的真缺陷）：

`README.md` / `README.en.md` 是**这个项目唯一的门面**，对外写着：

| 文档 | 宣称的数 | 实际 | 判定 |
|---|---|---|---|
| `README.md` | 「🤖 **9大AI服务**原生集成」 | 9 个服务被 README 自己列成「AI 服务」 | ✅ 当时是对的 |
| `README.md` | 「✅ **8个微服务**」（v1.0.0 更新日志） | 根 pom 里 **23 个** service 模块 | ❌ 漂了 15 |
| `README.md` | 「**70+单元测试**覆盖」 | 实际 **1140** 个 `@Test` | 🟡 保守（不假绿，但严重低估） |
| `README.en.md` | 「**100+ unit tests**」 | 实际 **1140** 个 `@Test` | 🟡 同上 |
| `README.en.md` | 「runs **81 automated quality gates**」 | 实际 **81** 道 | ✅ 当时是对的（**但今天加了这道闸门就是 82** → 立刻漂） |

📌 **为什么这类数字会漂**（规则 51 的老毛病）：脚本能算「事实」，但**没人检查「我关于事实的结论还对不对」**。
→ 每加一个服务 / 一道闸门 / 一批测试，README 里的数字就**默默过期** → 访客点进来发现对不上 → **「这项目文档不可信」**。
→ 而这**恰好是 GitHub issue #12 那句「一眼 AI 式生成出来」的核心依据**。

📌 **同类闸门已有先例**（同一族「宣称 ↔ 现实」）：
    `check-doc-compose-counts.py`  —— 文档里的 compose 服务数（只管 compose 这一个语义域）
    `check-doc-port-table.py`       —— 文档里的端口表
    `check-ai-claim-honesty.py`     —— 文档里的 AI/ML 能力宣称
    `check-seed-row-claims.py`      —— 文档里的种子行数
→ ✅ 本闸门管的是**「服务数 / 闸门数 / 测试数」这三个跨文档反复出现的口径**。

📌 **判据（三条，都不依赖网络 → 不会 flaky）**：

| 断言 | 内容 |
|---|---|
| **A** | 文档里「**N 个微服务**」/「**N microservices**」→ N 必须等于**根 pom 里 `*-service` + `erp-gateway` 的模块数** |
| **B** | 文档里「**N 道闸门**」/「**N automated quality gates**」→ N 必须等于 `scripts/check-*.py` 的**实际个数** |
| **C** | 文档里「**N 个单元测试**」/「**N unit tests**」/「**N+ 单元测试**」/「**N+ unit tests**」→ N 必须 ≤ **实际 `@Test` 数**（允许 `+` 的保守写法，但**不能吹大**） |

📌 **为什么 C 用「≤」而不是「=」**：
    「70+ 单元测试」是**保守写法**（真实 1140）→ 它**没说错**，只是过时。
    但「500 个单元测试」（真实 1140 倒没事，真实 100 时就是**吹牛**）→ **必须报红**。
→ 判据 = **不许吹大**（谎报），**允许低估**（过时但诚实）。
→ 📌 但「严重低估」本身也是问题（显得项目很小）→ 由人工在增长计划里跟踪，闸门不越权管（规则 116）。

📌 **为什么 A 不查「文档里提到的服务名」**：
    README 的服务清单**允许不全**（新手不需要知道全部 23 个）→ 泛扫 = 假红。
→ 只查**数量**这一个可校验的口径。

📌 **反向验证**（规则 40 / 75）：
① 把 README 里的「9大AI服务」改成「99大AI服务」→ A 报红；
② 把「81 automated quality gates」改成「800 automated quality gates」→ B 报红；
③ 把「70+ 单元测试」改成「7000+ 单元测试」→ C 报红；
④ 还原 → 全绿。

📌 **2026-12-18 第 4 版：范围扩展 + 两处盲区修补（实测反向验证 3/3 通过）**：

| # | 注入的缺陷 | 期望 | 实测 |
|---|---|---|---|
| ① | 把 `CONTRIBUTING.en.md` 的闸门数改回 **88**（范围外谎报） | 报红 3 处 | ✅ 报红 |
| ② | 在 `CONTRIBUTING.md`「**第 87 道闸门**」后面塞一句「另有 **999** 道闸门」 | 只红 999、**不**红序数 87 | ✅ 只红 999（序数被正确豁免） |
| ③ | 把 `CONTRIBUTING.en.md` 的「**23**-microservice」改成「**999**-microservice」 | 报红 | ✅ 报红（连字符盲区已修） |
| ④ | 还原 | 全绿 | ✅ 全绿 |

📌 **教训（比修 bug 本身更值钱）**：
    一道闸门的**扫描范围就是它的保护范围**。这道闸门的 docstring 自称管
    「跨文档反复出现的口径」，但范围里只有两个 README ——
    **英文贡献入口**（外部 PR 作者真正会读的那份）根本不在里面，
    于是它在 `CONTRIBUTING.en.md` 说「88 道」时**一个字都没说**。
    「范围外的谎报，闸门不会红」和「闸门失效」在外部看起来**完全一样**。

用法：
    python3 scripts/check-doc-claim-counts.py          # 巡检（有问题 → exit 1）
    python3 scripts/check-doc-claim-counts.py --verbose # 打印明细
"""

from __future__ import annotations

import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# ── 用户可见文档（📌 规则 156：扫描范围 = 保护范围）────────────────────
#
# 🔴 **2026-12-18 实测：原来的范围漏掉了整个「贡献者入口」**（本闸门第 4 版）
#
#    旧范围只有 `README.md` / `README.en.md`。而**外部贡献者在决定提不提 PR 之前
#    读的是 `CONTRIBUTING.md` / `CONTRIBUTING.en.md`**（PR #17 的作者就是读它的人），
#    文档首页 `docs/Home.md` 也是仓库内入口。
#
#    **实测后果**（2026-12-18，master = 89 道闸门）：
#      `CONTRIBUTING.en.md` 三处写着「**88** automated quality gates」
#      （第 12 / 141 / 258 行），而仓库实际是 **89** 道 →
#      **本闸门对这些完全失明**（`--verbose` 输出「1 处闸门数」，只数到了 README.en 那处）。
#
#    → 也就是说：这道闸门自称管「跨文档反复出现的口径」，但**最该被守住的那份文档
#      （英文贡献入口）根本不在它的扫描范围里** —— 这就是规则 156 说的
#      「扫描范围 = 保护范围」被违反时的样子：**范围外的谎报，闸门一个字都不会说**。
#
#    ✅ 修法：范围扩到「漏斗入口五件套」——
#       README（中/英）+ CONTRIBUTING（中/英）+ docs/Home.md
#
#    📌 **为什么不扩到 `docs/*.md` 全部**（规则 99：宁可漏报不要误报）：
#       实测 `docs/` 下大量文档写的是「**第 N 道闸门**」（序数 = 某道闸门的编号，
#       不是数量声明）与「前 80 道闸门全绿」（历史快照）→ 泛扫 = 必假红。
#       入口五件套是**访客/贡献者真正会先读到的**，其余文档留给人工。
DOC_FILES = [
    "README.md",
    "README.en.md",
    "CONTRIBUTING.md",
    "CONTRIBUTING.en.md",
    "docs/Home.md",
]

# 📌 **只在「句子里」找数字**，不看表格里孤零零的数字 —— 表格的列名不固定，
#    泛扫必假红（规则 99）。所以判据必须**贴着关键词**。
#
# 📌 **关键词前面必须允许 markdown 强调标记**（规则 100：只认一种写法 = 双向失明）——
#    🔴 **实测踩到的盲区**（2026-11-29，本闸门第二版）：
#        README.en.md 写的是「runs **81 automated quality gates** on every push」
#        → 数字和关键词之间隔着 `**`（加粗标记）
#        → 第一版正则要求「数字后面紧跟关键词」→ **匹配不上** → 闸门对这条**完全失明**
#        → 而这恰恰是**最该被守住的一条**（闸门数每天都在变）
#    ✅ 修法 = 中间允许 `*` / `_` / `` ` `` 等 markdown 行内标记。
# 📌 **必须是字符类**（`[\s*_`]`），不能写成 `\s*_*` —— 后者里那个 `*`
#    同时是**正则量词**（「重复前一个字符」）→ 语义完全跑偏。
#    🔴 **实测踩到的坑**（2026-11-29，本闸门第三版）：
#        GAP 写成 `r"[\s*_`]*"` → 匹配「7000+单元测试」时，
#        `(?:\+|个)?` 前面吃掉了 `+` 之后，后面的 GAP 把 `+` 当成量词 → **整条正则失配**
#        → 闸门对**「单元测试数量」这一条完全失明**（反向验证时才发现）
#    ✅ 正确写法 = `[\s*_`]*` —— `*` 在字符类里就是**字面量星号**。
#
# 🔴 **2026-12-18 第 5 处修补：GAP 必须收连字符 `-`（范围扩展时实测踩到）**
#
#    `CONTRIBUTING.en.md` 第 11 行写的是「a **23-microservice** Spring Cloud Alibaba backend」——
#    数字和关键词之间是**连字符**（英文复合形容词的标准写法，英文文档里极常见）。
#    旧 GAP 不含 `-` → 正则失配 → **闸门对这一条完全失明**：
#    就算把 23 改成 999，它也不会红。范围一扩到英文贡献入口，这条盲区就暴露了。
#    → 加进字符类（同样必须是**字符类**，写成 `\s*-*` 会变成量词）。
GAP = r"[\s*_`\-]*"
# 📌 **修饰词**：数字和关键词之间还可能夹着「automated」这类词
#    （「81 automated quality gates」）→ 必须认，否则对**最该守的一条**完全失明。
QUAL_GATE = r"(?:automated?|auto)?\s*"
# 📌 **关键词后面不能用 `\b`**（实测踩到的第二个坑）：
#    Python 的 `\b` 是 **ASCII 词边界**，而 CJK 字符在 Python 3 里**全是 `\w`**。
#    → 「单元测试覆盖」里「试」和「覆」**都是词字符** → **两者之间没有边界**
#    → `\b` 永远不成立 → **中文关键词后接 `\b` = 整条正则永远失配**。
#    🔴 后果（实测）：闸门对「N 个单元测试」这条**完全失明**，
#       而反向验证（注入「7000+单元测试覆盖」）时才发现。
#    ✅ 修法 = **只给英文关键词加 `\b`**，中文关键词**不加**。
#       （中文关键词本身已足够具体，不加边界不会误伤：前面已经要求紧邻数字。）
EN_WORD_END = r"(?![A-Za-z0-9_])"
# A：微服务数量
#    📌 **只认「微服务 / microservice」**，**不认「AI 服务 / AI services」** ——
#    「9大AI服务」是**精选子集**（9 个），而根 pom 里有 23 个 service 模块
#    → 两者**不是一个口径**，硬凑到一起 = 必假红（规则 99）。
#    AI 服务的口径 = README 自己那张服务表 → 属**人工维护的清单**，不由本闸门推导。
RE_MICROSERVICE = re.compile(
    r"(\d+)" + GAP + r"(?:\+|个)?" + GAP +
    r"(?:微服务|microservices?)" + EN_WORD_END,
    re.I,
)
# B：闸门数量
RE_GATE = re.compile(
    r"(\d+)" + GAP + r"(?:\+|道)?" + GAP + QUAL_GATE +
    r"(?:自动化质量闸门|质量闸门|闸门|quality gates?)" + EN_WORD_END,
    re.I,
)
# 🔴 **B 的反向形态：关键词在前、数字在后**（2026-12-24 实测抓到的盲区）
#
#    `docs/Home.md` 第 49 行的表格是这么写的：
#        | 🧪 **自动化闸门** | **92 道**，每次 push 都跑，红了不许合 |
#    → 「闸门」在数字**前面** → `RE_GATE`（数字必须在关键词前）**完全失配**
#    → 实测 `--verbose` 只报「5 处闸门数」，这一处**在闸门全绿的情况下漂着**。
#
#    📌 **这是规则 100 的「只认一种写法 = 双向失明」**：判据认了「92 道闸门」，
#       就对「自动化闸门 | 92 道」**一个字都不会说** —— 而后者是
#       `docs/Home.md`（仓库文档首页）里**唯一**的闸门数声明。
#
#    📌 **加宽前先量过（规则 99）**：这个形态在五件套里**恰好只命中 Home.md:49 一处**，
#       `GROWTH-PLAN.md` 里的 3 处（`自动化质量闸门 | **92**` / `闸门 81` /
#       `第 87 道闸门 2026-12-08`）**不在 DOC_FILES 里** → 不会误伤。
#       若哪天把 GROWTH-PLAN 纳入范围，必须先重扫一遍再决定豁免。
RE_GATE_REV = re.compile(
    r"(?:自动化质量闸门|质量闸门|自动化闸门|闸门|quality gates?)" + GAP +
    r"\|?" + GAP + r"(\d+)" + GAP + r"(?:道|个)?",
    re.I,
)
# C：单元测试数量（中文/英文）
RE_UNIT_TEST = re.compile(
    r"(\d+)" + GAP + r"(?:\+|个)?" + GAP +
    r"(?:单元测试|unit tests?)" + EN_WORD_END,
    re.I,
)

# 📌 **豁免**：句子里明确表示「历史快照 / 那时是 N 个」的 → 不判。
#    因为「v1.0.0 时是 8 个微服务」是**当时的真话**，不是谎报。
SNAPSHOT_MARKERS = (
    "当时", "快照", "历史", "起初", "最初", "曾经", "原来",
    "at the time", "snapshot", "historically", "originally", "back then",
)

# 📌 **判定粒度必须是「行 + 所属章节」**（规则 10 —— 照抄
#    `check-ai-claim-honesty.py` 的教训：只看行会把**诚实的规划/历史**判成谎报）。
#
#    🔴 **实测踩到的假阳性**（2026-11-29，本闸门第一版）：
#        README.md 第 448 行「- ✅ 8个微服务」在 `### v1.0.0 (2026-03-13)` 这个
#        **更新日志小节**下面 → 那是一条**2026-03-13 的历史记录**，不是当前状态声明。
#        第一版只看**行内文字** → 没认出它是历史快照 → **误报**（规则 99：
#        假阳性比假阴性更危险 → 会逼下一个人去「放松闸门」）。
#
#    ✅ 修法 = 命中位置向上找**最近的 markdown 标题**（`#`/`##`/`###`），
#        如果那个标题是**版本号形态**（`v1.0.0` / `v2.0.0`）→ 说明这一节是
#        **更新日志 / 版本历史** → 整节里的数字都是「当时的真话」→ 不判。
VERSION_HEADING_RE = re.compile(r"^#{1,6}\s*v?\d+\.\d+", re.I)


def nearest_heading(text: str, pos: int) -> str:
    """命中位置**上方最近的一个 markdown 标题**（不含该行本身的缩进）。"""
    start = text.rfind("\n", 0, pos) + 1
    prefix = text[:start]
    best = ""
    for line in prefix.split("\n"):
        s = line.strip()
        if s.startswith("#"):
            best = s
    return best


def read(path: str) -> str:
    with open(path, encoding="utf-8", errors="replace") as f:
        return f.read()


def actual_service_count() -> int:
    """根 pom 里 `*-service` + `erp-gateway` 的模块数。"""
    pom = read(os.path.join(REPO_ROOT, "pom.xml"))
    mods = re.findall(r"<module>([^<]+)</module>", pom)
    mods = [m.strip() for m in mods]
    return len([m for m in mods if m == "erp-gateway" or m.endswith("-service")])


def actual_gate_count() -> int:
    scripts = os.path.join(REPO_ROOT, "scripts")
    return len([f for f in os.listdir(scripts)
                if f.startswith("check-") and f.endswith(".py")])


def actual_test_count() -> int:
    """全仓 `src/test` 里 `@Test` 注解的个数（真实测试方法数）。"""
    total = 0
    for dirpath, dirnames, filenames in os.walk(REPO_ROOT):
        dirnames[:] = [d for d in dirnames
                       if d not in ("target", "node_modules", ".git", "dist", ".idea")]
        if "/src/test" not in dirpath.replace(os.sep, "/"):
            continue
        for fn in filenames:
            if not fn.endswith(".java"):
                continue
            with open(os.path.join(dirpath, fn), encoding="utf-8",
                      errors="replace") as f:
                total += f.read().count("@Test")
    return total


def line_of(text: str, pos: int) -> int:
    return text[:pos].count("\n") + 1


def context_of(text: str, pos: int) -> str:
    """取该命中所在**整行**（去掉 markdown 表格符），用于展示。"""
    start = text.rfind("\n", 0, pos) + 1
    end = text.find("\n", pos)
    if end == -1:
        end = len(text)
    return text[start:end].strip().strip("|").strip()


def is_snapshot(text: str, pos: int, ctx: str) -> bool:
    """这一处是不是**历史快照 / 版本记录**？（→ 当时的真话，不判）"""
    if any(k in ctx for k in SNAPSHOT_MARKERS):
        return True
    # 📌 所属小节是「更新日志 / 版本历史」→ 整节数字都是当时的真话
    heading = nearest_heading(text, pos)
    return bool(VERSION_HEADING_RE.match(heading))


def is_ordinal(text: str, pos: int) -> bool:
    """这一处是不是**序数引用**（「第 N 道闸门」= 某道闸门的编号，不是数量声明）？

    📌 **为什么必须有这个豁免**（2026-12-18 实测，随范围扩展一起踩到）：
        `CONTRIBUTING.md` / `docs/FAQ.md` 里有
        「状态由**第 87 道闸门** `check-repo-feature-claims.py` 守着」这种写法 ——
        这里的 87 是**那道闸门自己的编号**（编号永不复用，与文件数不恒等：
        第 86 道已移出仓库 → 文件数 89 ≠ 最大编号 90），
        **不是**「仓库里有 87 道闸门」的宣称。
        → 若不豁免，范围一扩到 CONTRIBUTING 就会**立刻假红**，
          而假红 = 逼下一个人去「放松闸门」（规则 99）。

    📌 **判据必须看数字前面的上下文，不能看整行**：
        整行里可能同时出现「第 87 道闸门」和「89 道闸门」两种东西
        → 按整行豁免会把**真的数量声明**一起放过（假绿）。
        所以只看命中位置**往前**的一小段。

    📌 **只看前面**：序数标记（「第」/「gate」/「#」）一定在数字**左边**
        （中文「第 87 道」；英文「gate #87」「gate 87」）。
    """
    back = text[max(0, pos - 16):pos]
    # 去掉数字与标记之间可能夹的 markdown / 空白 / 表格符
    tail = back.rstrip(" \t*_`>#-—·:：()（）")
    if tail.endswith("第"):
        return True
    low = tail.lower()
    return low.endswith("gate") or low.endswith("gates") or low.endswith("gate #") or low.endswith("#")


def main() -> int:
    verbose = "--verbose" in sys.argv

    services = actual_service_count()
    gates = actual_gate_count()
    tests = actual_test_count()

    findings = []
    checked = {"A": 0, "B": 0, "C": 0}
    # 📌 **B / B' 去重**（2026-12-24 新增 B' 时引入）：
    #    两条正则的匹配区间不同 → 同一条声明可能被两条都命中 → 报两次。
    #    按 (文件, 行, 数字) 去重，**并且把 B 已命中的登记进去**
    #    （否则 B' 会把 B 报过的同一条再报一遍 = 读者以为有两个问题）。
    seen_gate_claims = set()

    for rel in DOC_FILES:
        path = os.path.join(REPO_ROOT, rel)
        if not os.path.exists(path):
            continue
        text = read(path)

        # ── A：微服务数量 ───────────────────────────────────────────
        for m in RE_MICROSERVICE.finditer(text):
            claimed = int(m.group(1))
            line = line_of(text, m.start())
            ctx = context_of(text, m.start())
            if is_snapshot(text, m.start(), ctx) or is_ordinal(text, m.start()):
                continue
            checked["A"] += 1
            if claimed != services:
                findings.append(
                    f"[A] `{rel}:{line}` 说「**{claimed}** 个微服务」，"
                    f"但根 pom 里实际有 **{services}** 个 service 模块"
                    f" → **对外宣称的数量已漂**"
                    f"（当前实际：`{services}`）"
                )

        # ── B：闸门数量 ─────────────────────────────────────────────
        for m in RE_GATE.finditer(text):
            claimed = int(m.group(1))
            line = line_of(text, m.start())
            ctx = context_of(text, m.start())
            if is_snapshot(text, m.start(), ctx) or is_ordinal(text, m.start()):
                continue
            checked["B"] += 1
            seen_gate_claims.add((rel, line, claimed))
            if claimed != gates:
                findings.append(
                    f"[B] `{rel}:{line}` 说「**{claimed}** 道/个质量闸门」，"
                    f"但 `scripts/check-*.py` 实际有 **{gates}** 道"
                    f" → **对外宣称的数量已漂**"
                    f"（当前实际：`{gates}`）"
                )

        # ── B'：闸门数量（**关键词在前、数字在后**的表格形态）────────
        #    📌 2026-12-24 新增：原判据要求「数字在关键词前」，
        #       对 `| 🧪 **自动化闸门** | **92 道** |` 这种写法**完全失明**。
        #    📌 **豁免规则与 B 完全一致**（历史快照 / 序数引用都不判）。
        #    📌 **去重**：同一条声明若已被 B 命中过，不重复计数 ——
        #       数字位置不同 → 两条正则的匹配区间不同，按 (行, 数字) 去重。
        for m in RE_GATE_REV.finditer(text):
            claimed = int(m.group(1))
            line = line_of(text, m.start())
            ctx = context_of(text, m.start())
            if is_snapshot(text, m.start(), ctx) or is_ordinal(text, m.start()):
                continue
            key = (rel, line, claimed)
            if key in seen_gate_claims:
                continue
            seen_gate_claims.add(key)
            checked["B"] += 1
            if claimed != gates:
                findings.append(
                    f"[B] `{rel}:{line}` 说「质量闸门 **{claimed}** 道」"
                    f"（关键词在数字**前**的表格形态），"
                    f"但 `scripts/check-*.py` 实际有 **{gates}** 道"
                    f" → **对外宣称的数量已漂**"
                    f"（当前实际：`{gates}`）"
                )

        # ── C：单元测试数量（不许吹大）────────────────────────────────
        for m in RE_UNIT_TEST.finditer(text):
            claimed = int(m.group(1))
            line = line_of(text, m.start())
            ctx = context_of(text, m.start())
            if is_snapshot(text, m.start(), ctx) or is_ordinal(text, m.start()):
                continue
            checked["C"] += 1
            if claimed > tests:
                findings.append(
                    f"[C] `{rel}:{line}` 说「**{claimed}** 个单元测试」，"
                    f"但全仓 `src/test` 里只有 **{tests}** 个 `@Test`"
                    f" → **吹大**（对外宣称 > 实际存在）"
                )

    if findings:
        print("❌ 文档数量声明闸门：发现 %d 处问题\n" % len(findings))
        for f in findings:
            print("  " + f)
        print(
            "\n📌 规则 51：**手写结论会静默过期** —— 脚本只算事实，"
            "不检查「我关于这些事实的结论还对不对」。\n"
            "   对外宣称的数字一旦漂了，访客点进来第一眼就发现对不上"
            " → 「这项目文档不可信」。\n"
            "✅ 修法：改成实际值（服务数 %d / 闸门数 %d / 测试数 %d）。" % (services, gates, tests)
        )
        return 1

    if verbose:
        print("  实际值：微服务 %d 个 / 闸门 %d 道 / @Test %d 个" % (services, gates, tests))
    print("✅ 文档数量声明：%d 处微服务数 / %d 处闸门数 / %d 处测试数 均与仓库一致"
          % (checked["A"], checked["B"], checked["C"]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
