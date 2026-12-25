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

📌 **2026-12-22 扩展：把 `homepage`（侧边栏 Website）纳入判据**。

   🔴 **为什么扩**（当天实测）：本闸门原本只守 `Discussions` 一个开关
   （`FEATURE_ALIASES = ["Discussions"]`），于是仓库级设置里**另外三样东西**全部落在
   所有闸门之外：

   | 仓库级设置 | 2026-12-21 实测状态 | 后果 |
   |---|---|---|
   | `homepage`（侧边栏 Website） | `null` | 访客**点进 README 之前**就能看到的位置空着 |
   | `has_wiki` | `true` 但 `git ls-remote …wiki.git` → **Repository not found**（零页面） | 侧边栏挂着 Wiki，点进去是空的 → 「半成品」印象 |

   → 2026-12-22 已修：`has_wiki=false`（空 Wiki 关掉）、`homepage` 指向 `docs/Home.md`。
   → **但「修好」不等于「守得住」** —— 下一个人把 homepage 改成一个不存在的域名
     （**这正是 issue #15「老哥，你的连接打不开了」的成因**：README 曾挂 `erp.demo.com`），
     本闸门原本**一个字都不会说**。

   ✅ **新增判据（D / E / F / G，全部不联网）**：

| 断言 | 内容 |
|---|---|
| **D** | 真相来源 `docs/.repo-homepage` 必须存在且非空 → 否则**报红**（判据瞎了，规则 79：不能静默绿） |
| **E** | 必须是 `http(s)://`，且 **host 必须在 `docs/.allowed-domains` 白名单内** → 否则报红（挡住保留/占位/非自有域名） |
| **F** | 路径**不得命中** `docs/.disabled-endpoints` 黑名单片段（如 `/blob/main` —— 本仓库默认分支是 master） |
| **G** | 若指向**本仓库**的 `blob`/`tree` 链接 → `git cat-file -e <ref>:<path>` 必须成功（本地可判，**不联网**） |

   📌 **判据为什么不联网**（规则 99）：`curl` 打首页会 flaky → 红绿随机 → 逼人放松闸门。
   → 联网那一步单独放在 `--sync-homepage`（显式触发），判据只读本地文件。

   📌 **已知能力边界（如实写）**：
   - `docs/.repo-homepage` 是**快照**，不会自动跟上 GitHub 上的改动 → 改完 homepage 必须跑
     `python3 scripts/check-repo-feature-claims.py --sync-homepage`（与 `.repo-features` 同性质）。
   - 判据 G 只对**本仓库**（`nplszfl/OmniTradeERP`）的链接做 git 存在性校验；
     指向别的仓库/站点的 homepage 只过 E/F（host 白名单 + 路径黑名单）。

📌 **反向验证（新增部分）**：
   ④ 把 homepage 改成 `https://erp.demo.com/`（非白名单域名）→ E 报红；
   ⑤ 把 homepage 改成 `.../blob/main/docs/Home.md`（死路径）→ F **和** G 报红；
   ⑥ 把 homepage 改成 `.../blob/master/docs/不存在.md` → G 报红；
   ⑦ 把 `docs/.repo-homepage` 清空 → D 报红；
   ⑧ 还原 → 必须 exit 0。

用法：
    python3 scripts/check-repo-feature-claims.py          # 巡检（有问题 → exit 1）
    python3 scripts/check-repo-feature-claims.py --verbose # 打印每处判定细节
    python3 scripts/check-repo-feature-claims.py --sync-homepage  # 显式联网刷新 docs/.repo-homepage
"""

from __future__ import annotations

import os
import re
import subprocess
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# ── 真相来源文件 ──────────────────────────────────────────────
FEATURES_FILE = os.path.join(REPO_ROOT, "docs", ".repo-features")
HOMEPAGE_FILE = os.path.join(REPO_ROOT, "docs", ".repo-homepage")
ALLOWED_DOMAINS_FILE = os.path.join(REPO_ROOT, "docs", ".allowed-domains")
DISABLED_ENDPOINTS_FILE = os.path.join(REPO_ROOT, "docs", ".disabled-endpoints")

# 📌 判据 G 只对**本仓库**的 blob/tree 链接做 git 存在性校验（本地可判，不联网）
SELF_REPO = "nplszfl/OmniTradeERP"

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

    # 📌 **联网的那一步单独放在这里**（显式触发）—— 判据本身不联网（规则 99）。
    if "--sync-homepage" in sys.argv:
        return sync_homepage()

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

    # ── D/E/F/G：homepage（侧边栏 Website）── 2026-12-22 新增 ──────────
    hp_findings = check_homepage(verbose)
    for f in hp_findings:
        findings.append(f)

    # ── H：开关 = true 但内容数 = 0（「开了但没内容」）── 2026-12-25 新增 ──
    for f in check_empty_surfaces(feats, verbose):
        findings.append(f)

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
            "并跑 `python3 scripts/sync-repo-features.py` 刷新真相来源文件。\n"
            "   → homepage 相关的红：改 GitHub 上的 homepage，"
            "再跑 `python3 scripts/check-repo-feature-claims.py --sync-homepage`。"
        )
        return 1

    if verbose:
        print("  实际值：has_discussions=%s（来自 docs/.repo-features）" % actual_str)
        print("  实际值：homepage=%s（来自 docs/.repo-homepage）" % read_homepage() or "（空）")
    print("✅ 仓库级功能宣称：%d 处否定宣称 / %d 处带值断言 / %d 处肯定宣称 均与仓库一致"
          % (checked["A"], checked["B"], checked["C"]))
    print("✅ 仓库 homepage（侧边栏 Website）判据 D/E/F/G 通过：%s" % read_homepage())
    return 0


# ══════════════════════════════════════════════════════════════════════
# homepage（侧边栏 Website）判据 —— 2026-12-22 新增
# ══════════════════════════════════════════════════════════════════════

def read_homepage() -> str:
    """读 `docs/.repo-homepage` 的第一行非注释内容（空 → 返回 ''）。"""
    if not os.path.exists(HOMEPAGE_FILE):
        return ""
    for raw in read(HOMEPAGE_FILE).split("\n"):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        return line.split("#", 1)[0].strip()
    return ""


def parse_list_file(path: str) -> list:
    """读 `docs/.allowed-domains` / `docs/.disabled-endpoints` 的一行一项清单。"""
    items = []
    if not os.path.exists(path):
        return items
    for raw in read(path).split("\n"):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        items.append(line.split("#", 1)[0].strip())
    return [i for i in items if i]


def sync_homepage() -> int:
    """显式联网刷新 `docs/.repo-homepage`（判据本身不联网 → 规则 99）。"""
    try:
        out = subprocess.check_output(
            ["gh", "api", "repos/" + SELF_REPO, "--jq", ".homepage"],
            text=True, stderr=subprocess.PIPE,
        ).strip()
    except (subprocess.CalledProcessError, FileNotFoundError) as e:
        print("❌ 拉取 homepage 失败：%s" % str(e)[:200])
        print("   → 确认 `gh` 已登录：`gh auth status`")
        return 1
    if out == "null":
        out = ""
    header = (
        "# 仓库侧边栏 Website（`homepage` 字段）—— 第 87 道闸门判据 D/E/F/G 的真相来源\n"
        "#\n"
        "# 📌 **本文件是快照**，由 `python3 scripts/check-repo-feature-claims.py --sync-homepage`\n"
        "#    从 GitHub API 实拉生成。判据本身**不联网**（规则 99：联网会 flaky）。\n"
        "# 📌 改了 GitHub 上的 homepage 之后必须回来跑一次 `--sync-homepage`，\n"
        "#    否则闸门拿的是过期快照（与 docs/.repo-features 同性质）。\n"
        "#\n"
        "# ── 格式 ───────────────────────────────────────────────────────────────\n"
        "#   第一行非注释内容 = homepage URL（留空表示 GitHub 上是 null）\n"
        "#\n"
        "# 📌 **2026-12-22 实测**：此前 homepage 一直是 `null`（侧边栏 Website 空着），\n"
        "#    而 `has_wiki=true` 却零页面 → 两个「开了但没内容」型缺口，同日已修。\n"
        "#\n"
    )
    with open(HOMEPAGE_FILE, "w", encoding="utf-8") as f:
        f.write(header + (out if out else "") + "\n")
    print("✅ 已刷新：docs/.repo-homepage → %s" % (out if out else "（空）"))
    return 0


def check_homepage(verbose: bool = False) -> list:
    """判据 D/E/F/G。返回 findings 列表（空 = 全通过）。"""
    findings = []

    # ── D：真相来源必须存在且非空 ─────────────────────────────
    #    📌 **不能静默绿**（规则 79）：快照缺失 = 判据瞎了 = 必须红。
    homepage = read_homepage()
    if not homepage:
        findings.append(
            "[D] `docs/.repo-homepage` 缺失或为空 → **判据瞎了**（规则 79：不能静默绿）。\n"
            "      ✅ 修法：`python3 scripts/check-repo-feature-claims.py --sync-homepage`\n"
            "      📌 侧边栏 Website 空着 = 访客点进 README 之前就少一个入口"
            "（2026-12-21 实测 homepage 一直是 null）。"
        )
        return findings

    # ── E：必须是 http(s) 且 host 在白名单内 ──────────────────
    m = re.match(r"^(https?)://([^/\s?#]+)(/.*)?$", homepage, re.I)
    if not m:
        findings.append(
            "[E] homepage 不是合法的 http(s) URL：`%s`\n"
            "      ✅ 修法：改成 `https://<白名单域名>/<路径>`" % homepage[:120]
        )
        return findings

    host = m.group(2).lower()
    path = m.group(3) or "/"
    allowed = [d.lower() for d in parse_list_file(ALLOWED_DOMAINS_FILE)]
    if host not in allowed:
        findings.append(
            "[E] homepage 的域名 `%s` **不在 `docs/.allowed-domains` 白名单内** → `%s`\n"
            "      📌 允许的域名：%s\n"
            "      📌 **这正是 issue #15「老哥，你的连接打不开了」的成因** ——\n"
            "         README 曾挂 `erp.demo.com`（无 DNS 记录、且不是我们拥有的域名）。\n"
            "      ✅ 修法：换成本仓库真实存在的地址，或把域名加进白名单（先确认它真能解析）。"
            % (host, homepage[:120], ", ".join(allowed) or "（白名单为空）")
        )

    # ── F：路径不得命中死路径黑名单 ───────────────────────────
    disabled = parse_list_file(DISABLED_ENDPOINTS_FILE)
    hit = [frag for frag in disabled if frag in path]
    if hit:
        findings.append(
            "[F] homepage 的路径命中 `docs/.disabled-endpoints` 死路径黑名单：%s → `%s`\n"
            "      📌 本仓库默认分支是 **master**，不是 main → `/blob/main` 下任何文件都是 404。\n"
            "      ✅ 修法：把路径里的 %s 换成真实存在的路径。"
            % (", ".join(hit), homepage[:120], ", ".join(hit))
        )

    # ── G：本仓库 blob/tree 链接 → git 对象必须存在（本地可判，不联网）──
    #    📌 只对**本仓库**的链接判；指向别的仓库/站点的 homepage 只过 E/F。
    #    🔴 **正则必须认 `/<owner>/<repo>/blob/<ref>/<path>` 这个真实形状** ——
    #       第一版写的是 `^/(?:blob|tree)/...`，而真实 URL 的 path 以 `/<owner>/<repo>` 开头
    #       → **永远匹配不上 → 判据静默失效 = 假绿**（规则 79）。
    sm = re.match(
        r"^/([^/]+)/([^/]+)/(?:blob|tree)/([^/]+)/(.*)$", path, re.I
    )
    if sm and host == "github.com":
        owner, repo, ref, obj_path = (
            sm.group(1).lower(), sm.group(2).lower(),
            sm.group(3), sm.group(4).split("?", 1)[0].split("#", 1)[0],
        )
        if "%s/%s" % (owner, repo) == SELF_REPO.lower():
            try:
                subprocess.check_call(
                    ["git", "-C", REPO_ROOT, "cat-file", "-e", "%s:%s" % (ref, obj_path)],
                    stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                )
            except subprocess.CalledProcessError:
                findings.append(
                    "[G] homepage 指向本仓库的 `%s`，但 `git cat-file -e %s:%s` **失败**\n"
                    "      → 该 ref/路径**在本地仓库里不存在** → 点开大概率 404。\n"
                    "      ✅ 修法：确认分支名（本仓库是 master）与文件路径都真实存在。"
                    % (path, ref, obj_path)
                )
            except FileNotFoundError:
                # 没有 git → 保守不判（规则 99：宁可漏报不要误报）
                if verbose:
                    print("  ℹ️ 找不到 `git`，跳过判据 G")

    return findings


def parse_counts(path: str) -> dict:
    """读 `docs/.repo-features` 里的**内容计数**（`key = <int>`）。

    📌 **为什么不复用 `parse_features`**：那个函数只认 `true`/`false`，
       遇到 `projects_items = 1` 会**静默跳过** → 计数永远读不到 → 判据 H 全瞎
       → **真空绿**（规则 79）。所以计数单独解析，且**必须能解析出 0**
       （`0` 是有效值 = 「开着但空的」，绝不能被当成「没有这一项」）。
    """
    counts = {}
    if not os.path.exists(path):
        return counts
    for raw in read(path).split("\n"):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if "=" not in line:
            continue
        k, v = line.split("=", 1)
        k = k.strip().lower()
        v = v.split("#", 1)[0].strip()
        if not re.match(r"^\d+$", v):
            continue
        counts[k] = int(v)
    return counts


# 开关 key → 内容计数 key
#    📌 只登记**本仓库真的对外挂着入口**的两个功能（规则 99：不硬凑）。
#    Wiki / Pages / Sponsors 在本仓库是**关着**的 → 没有「开着但空」这个形状。
SURFACE_COUNT_KEYS = {
    "projects": "projects_items",
    "discussions": "discussions_count",
}


def check_empty_surfaces(feats: dict, verbose: bool = False) -> list:
    """判据 H：**开关 = true 但内容数 = 0** → 侧边栏挂着入口、点进去是空的。

    🔴 **为什么要有这条**（2026-12-25 实测）：
       `has_projects=true` 而 `projectsV2.totalCount=0` 这个缺口
       **2026-12-22 就被记录进 GROWTH-PLAN 的「下一步」**，到 2026-12-25 才修 ——
       **拖了 3 天，没有任何一道闸门说过一个字**。
       原因是本闸门原本只守「**文档宣称** vs **开关**」，
       守不住「**开关** vs **里面有没有东西**」。

    📌 **不联网**（规则 99）：计数来自 `docs/.repo-features` 快照，
       由 `scripts/sync-repo-features.py --write` 实拉。

    📌 **计数缺失 = 判据瞎了 → 报红**（规则 79，不能静默绿）。
       ⚠️ 这**不是**「按日期过期报红」那种时间炸弹：计数不会随时间变化，
       只有**内容真的变了**（建了/删了看板、发了/删了帖）才会漂。
    """
    findings = []
    counts = parse_counts(FEATURES_FILE)

    for feature, count_key in sorted(SURFACE_COUNT_KEYS.items()):
        if not feats.get(feature):
            continue          # 功能是关的 → 没有「开着但空」这个形状
        if count_key not in counts:
            findings.append(
                "[H] `docs/.repo-features` 里**缺少内容计数** `%s`（而 `%s = true`）\n"
                "      → 判据瞎了（规则 79：不能静默绿）—— 快照是旧的或从没跑过计数。\n"
                "      ✅ 修法：`python3 scripts/sync-repo-features.py --write`"
                % (count_key, feature)
            )
            continue
        n = counts[count_key]
        if n == 0:
            findings.append(
                "[H] `%s = true` 但 `%s = 0` → **侧边栏挂着入口，点进去是空的**\n"
                "      → 访客看到的是「半成品」印象（与 2026-12-22 修掉的「空 Wiki」同性质）。\n"
                "      ✅ 两条修法，二选一：\n"
                "         ① **放真内容**（本仓库 2026-12-25 走的就是这条：建公开路线图看板）；\n"
                "         ② **把开关关掉**（`gh api -X PATCH repos/O/R -F %s=false`），\n"
                "            侧边栏少一个空入口 —— 之后再跑一次 sync 刷新快照。"
                % (feature, count_key, "has_" + feature)
            )
        elif verbose:
            print("  ℹ️ [H] %s = true，%s = %d（非空）" % (feature, count_key, n))

    return findings


if __name__ == "__main__":
    sys.exit(main())
