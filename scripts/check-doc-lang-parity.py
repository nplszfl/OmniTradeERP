#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 89 道闸门：英文文档的**语言一致性**（语言切换器必须是真链接 + 英文文档不许静默指向中文文档）。

📌 **为什么需要这道闸门**（2026-12-11 实测踩出来的真缺陷）：

`README.en.md` 是本仓库**唯一的英文门面**，但它有两个断点（都是实测）：

| 断点 | 实测形状 | 后果 |
|---|---|---|
| **① 语言切换器是假链接** | `README.en.md` 第 13 行写的是 `**中文文档**` —— **加粗的纯文本**，不是 markdown 链接 | 看着能点，点了**什么都不会发生**；而中文 README 那边的 `[🌐 English](README.en.md)` 却是**真链接** → **只能单向切换** |
| **② 英文 README 静默把读者送进中文文档** | `[📖 Full Docs](docs/Home.md)` / `[CONTRIBUTING.md](CONTRIBUTING.md)` / `[`GROWTH-PLAN.md`](GROWTH-PLAN.md)` 的**链接文字里没有任何语言提示** | 英文读者点进去 → 一屏中文 → **看不懂就掉头走**（漏斗流失点） |

📌 **为什么不用「把文档全翻成英文」来解决**：翻译是**内容工作**，闸门管不了；
闸门能管的是「**不许在没提示的情况下把英文读者送进中文**」——
这条是**结构性的**：翻译做没做完都不该破。

📌 **判据（三条，都不依赖网络 → 不会 flaky）**：

| 断言 | 内容 |
|---|---|
| **C1** | `README.md` 与 `README.en.md` 必须**互相有真的 markdown 链接**（语言切换器不许是纯文本） |
| **C2** | 任何 `*.en.md` 文档里的**相对 `.md` 链接**：目标要么是英文文档（`*.en.md`），要么是**同一篇文档的中文对偶**，要么**链接文字里含中文**（= 明确告诉读者「接下来是中文」）→ 三者都不满足 → 报红 |
| **C3** | **贡献入口必须双语**：`CONTRIBUTING.md` 与 `CONTRIBUTING.en.md` 必须**同时存在** |

📌 **为什么 C2 用「链接文字含中文」而不是「目标必须是英文」**：
后者一旦有中文文档就会逼着人维护一份越来越长的豁免清单 → 闸门被绕过（规则 99）；
前者只要求「**说清楚**」→ 文档可以随时还是中文，代价是**明确标一个「（中文）」**
→ 读者有知情权 → 这才是「不许骗人」而不是「不许有中文」。

📌 **为什么 C3 单独立一条**：贡献入口是**外部人唯一必读的一页**
（外部 PR #17 的作者就是读它决定要不要提的）→ 它一旦退回纯中文，
「欢迎外部贡献」这个信号对不懂中文的人就是假的。

📌 **已知边界（诚实记录，不藏）**：
- **只判相对 `.md` 链接**：外链（http/https）是第 67 道闸门 `check-doc-links.py` 的职责 → 不重复管。
- **只看链接文字本身**：如果作者在**同一行的别处**写了「Chinese」，本闸门**不认** → 属漏报。
  → 📌 判据取「链接文字」是因为它**跟着链接走**，不会漂。
- **不检查正文语言**：一篇英文文档里混进中文段落 → 不判（那不是本闸门的事）。
- **只看 `*.en.md`**：中文文档之间互链不受限制。
- **目标文件不存在**时不判（那是第 67 道闸门的 C4）→ 避免两个闸门对同一件事各报一次。

📌 **反向验证**（规则 40 / 75）：
① 把 `README.en.md` 的语言切换器改回 `**中文文档**`（纯文本）→ **C1 报红**；
② 把英文文档里指向中文文档的**链接文字里的中文去掉** → **C2 报红**；
③ 删掉 `CONTRIBUTING.en.md` → **C3 报红**；
④ 全部还原 → **全绿**。

用法：
    python3 scripts/check-doc-lang-parity.py           # 巡检（有问题 → exit 1）
    python3 scripts/check-doc-lang-parity.py --selftest # 自检
    python3 scripts/check-doc-lang-parity.py --verbose  # 打印明细
"""

from __future__ import annotations

import glob
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# ── 英文文档的命名约定：`*.en.md` ──────────────────────────────────────
EN_DOC_GLOBS = ["*.en.md", "docs/*.en.md"]

# ── markdown 链接（**排除图片** `![...](...)`）───────────────────────────
#    📌 排除图片：图片的 alt 文字不该被当成「语言提示」。
MD_LINK = re.compile(
    r"(?<!!)\[([^\]\n]*)\]\(\s*<?([^)\s>]+)>?(?:\s+[\"'][^\"']*[\"'])?\s*\)")

# ── 中日韩字符（用来判断「链接文字有没有标明接下来是中文」）────────────
CJK = re.compile(r"[\u3400-\u9fff\u3000-\u303f\uff00-\uffef]")

# ── 贡献入口（必须双语）────────────────────────────────────────────────
CONTRIB_ZH = "CONTRIBUTING.md"
CONTRIB_EN = "CONTRIBUTING.en.md"

# ── 语言切换器这一对 ─────────────────────────────────────────────────
#    📌 **是「列表 of 二元组」**，不是「一个二元组」——
#    第一版写成 `README_PAIR = ("README.md", "README.en.md")` 然后
#    `for src, dst in README_PAIR` → **每个字符串被拆成两个字符** → ValueError。
#    → 教训：写死「两个东西」时，用**显式的列表 of 列表**，
#      否则以后加第三种语言（Xxx.en.md / Xxx.ja.md）时会静默炸。
#
#    📌 **两个方向都要查**（`README.md → README.en.md` 和 `README.en.md → README.md`）——
#    只查一个方向会漏掉「单向切换」这个**正是本闸门要抓的**病灶：
#    中文 README 的 `[🌐 English]` 是真链接、英文 README 的 `**中文文档**` 是纯文本
#    → 看起来「有切换器」，实际上**只能从中文切到英文，切不回来**。
README_PAIR = [("README.md", "README.en.md"), ("README.en.md", "README.md")]


# ── 基础工具 ──────────────────────────────────────────────────────────

def read(rel):
    """读仓库内文件；不存在返回 None。"""
    path = os.path.join(REPO_ROOT, rel)
    if not os.path.exists(path):
        return None
    with open(path, encoding="utf-8", errors="replace") as f:
        return f.read()


def english_docs():
    """仓库里所有英文文档（`*.en.md`）。"""
    out = []
    for pattern in EN_DOC_GLOBS:
        for p in sorted(glob.glob(os.path.join(REPO_ROOT, pattern))):
            out.append(os.path.relpath(p, REPO_ROOT))
    return out


def counterpart(doc_rel):
    """`X.en.md` 的中文对偶是 `X.md`；不是英文文档则返回 None。"""
    if not doc_rel.endswith(".en.md"):
        return None
    return doc_rel[: -len(".en.md")] + ".md"


def resolve(doc_rel, url):
    """相对链接 → 仓库内相对路径。

    返回 None 表示「本闸门不判」：外链 / 锚点 / 逃出仓库 / **目标文件不存在**
    （文件存在性是第 67 道闸门 C4 的职责 → 不重复报）。
    """
    if not url or url.startswith("#") or "://" in url or url.startswith("mailto:"):
        return None
    path_part = url.split("?", 1)[0].split("#", 1)[0]
    if not path_part:
        return None
    base = os.path.dirname(os.path.join(REPO_ROOT, doc_rel))
    target = os.path.normpath(os.path.join(base, path_part))
    if not target.startswith(os.path.abspath(REPO_ROOT)):
        return None
    if not os.path.exists(target):
        return None
    return os.path.relpath(target, REPO_ROOT)


def links_of(text):
    """→ [(行号, 链接文字, url)]"""
    out = []
    for i, line in enumerate(text.split("\n"), 1):
        for m in MD_LINK.finditer(line):
            out.append((i, m.group(1), m.group(2)))
    return out


# ── C1：语言切换器必须是真链接 ────────────────────────────────────────

def c1_findings(resolve_fn=resolve):
    findings = []
    for src, dst in README_PAIR:
        text = read(src)
        if text is None:
            findings.append(("C1", src, 0,
                             "文件缺失 → 语言切换器无处可指"))
            continue
        ok = False
        for _ln, _label, url in links_of(text):
            if resolve_fn(src, url) == dst:
                ok = True
                break
        if not ok:
            findings.append(("C1", src, 0,
                             "语言切换器**不是真的 markdown 链接**（应指向 `%s`）→ "
                             "访客看着能点，点了什么都不会发生" % dst))
    return findings


# ── C2：英文文档不许静默指向中文文档 ──────────────────────────────────

def c2_findings_for(doc_rel, text, resolve_fn=resolve):
    """某一篇英文文档的 C2 判定。"""
    findings = []
    cp = counterpart(doc_rel)
    for ln, label, url in links_of(text):
        if not url.lower().endswith(".md"):
            continue                      # 非 markdown 目标 → 不判
        target = resolve_fn(doc_rel, url)
        if target is None:
            continue                      # 外链 / 锚点 / 文件不存在 → 不判
        if target.endswith(".en.md"):
            continue                      # 英文文档 → 放行
        if cp and target == cp:
            continue                      # 同一篇文档的中文对偶 → 放行
        if CJK.search(label):
            continue                      # 链接文字已标明是中文 → 放行
        findings.append(("C2", doc_rel, ln,
                         "指向中文文档 `%s`，但**链接文字里没有任何语言提示**"
                         "（链接文字 = 「%s」）→ 英文读者点进去一屏中文 → 掉头走"
                         % (target, label)))
    return findings


def c2_findings():
    findings = []
    for rel in english_docs():
        text = read(rel)
        if text is None:
            continue
        findings.extend(c2_findings_for(rel, text))
    return findings


# ── C3：贡献入口必须双语 ──────────────────────────────────────────────

def c3_findings():
    findings = []
    for rel in (CONTRIB_ZH, CONTRIB_EN):
        if not os.path.exists(os.path.join(REPO_ROOT, rel)):
            findings.append(("C3", rel, 0,
                             "贡献入口缺 `%s` → 贡献者入口不是双语的"
                             "（外部 PR #17 的作者就是读它决定要不要提的）" % rel))
    return findings


# ── 自检（规则 40 / 75）────────────────────────────────────────────────

def _selftest():
    failures = []

    # ① 指向中文文档 + 链接文字含中文 → 放行
    def fake_resolve(mapping):
        def _r(doc_rel, url):
            return mapping.get(url)
        return _r

    ok_case = ("[📖 完整文档（中文）](docs/Home.md)\n")
    got = c2_findings_for("README.en.md", ok_case,
                          fake_resolve({"docs/Home.md": "docs/Home.md"}))
    if got:
        failures.append("① 链接文字已标明中文：期望 0 命中，实际 %s" % got)

    # ② 指向中文文档 + 链接文字不含中文 → 必须抓到
    bad_case = ("[📖 Full Docs](docs/Home.md)\n")
    got = c2_findings_for("README.en.md", bad_case,
                          fake_resolve({"docs/Home.md": "docs/Home.md"}))
    if len(got) != 1:
        failures.append("② 链接文字没标语言：期望抓到 1 处，实际 %s（假绿）"
                        % (got or "（无）"))

    # ③ 指向英文文档 → 放行
    en_case = ("[Contributing](CONTRIBUTING.en.md)\n")
    got = c2_findings_for("README.en.md", en_case,
                          fake_resolve({"CONTRIBUTING.en.md": "CONTRIBUTING.en.md"}))
    if got:
        failures.append("③ 指向英文文档：期望 0 命中，实际 %s" % got)

    # ④ 指向自己的中文对偶 → 放行
    cp_case = ("[中文版](CONTRIBUTING.md)\n")
    got = c2_findings_for("CONTRIBUTING.en.md", cp_case,
                          fake_resolve({"CONTRIBUTING.md": "CONTRIBUTING.md"}))
    if got:
        failures.append("④ 指向本文档的中文对偶：期望 0 命中，实际 %s" % got)

    # ⑤ 非 markdown 目标（图片 / 锚点）→ 不判
    other_case = ("![Dashboard](docs/images/dashboard.png)\n"
                  "[Quick Start](#-quick-start)\n")
    got = c2_findings_for("README.en.md", other_case,
                          fake_resolve({"docs/images/dashboard.png": "x.png"}))
    if got:
        failures.append("⑤ 图片 / 锚点：期望 0 命中，实际 %s" % got)

    # ⑥ 真实仓库文档 → 必须 0 命中（否则说明 README 自己就在骗人）
    for rel in english_docs():
        text = read(rel)
        if text is None:
            continue
        got = c2_findings_for(rel, text)
        if got:
            failures.append("⑥ 真实文档 `%s`：期望 0 命中，实际 %s"
                            % (rel, [(f[2], f[3][:60]) for f in got]))

    if failures:
        print("❌ 英文文档语言一致性闸门自检：%d 项失败\n" % len(failures))
        for f in failures:
            print("  - " + f)
        return 1

    print("✅ 英文文档语言一致性闸门自检：6/6 通过")
    print("   ① 链接文字标明中文 → 放行")
    print("   ② 链接文字没标语言 → 抓到")
    print("   ③ 指向英文文档 → 放行")
    print("   ④ 指向本文档的中文对偶 → 放行")
    print("   ⑤ 图片 / 锚点 → 不判")
    print("   ⑥ 真实仓库文档 → 0 命中")
    return 0


def main() -> int:
    verbose = "--verbose" in sys.argv
    if "--selftest" in sys.argv:
        return _selftest()

    findings = c1_findings() + c2_findings() + c3_findings()

    if verbose:
        print("=== 英文文档 ===")
        for rel in english_docs():
            print("  - %s" % rel)
        print("=== 语言切换器 ===")
        for src, dst in README_PAIR:
            text = read(src) or ""
            hit = [u for _l, _t, u in links_of(text)
                   if resolve(src, u) == dst]
            print("  %s → %s : %s" % (src, dst, "✅ 真链接" if hit else "❌ 不是链接"))
        print()

    if not findings:
        print("✅ 英文文档语言一致性：语言切换器是真链接，英文文档没有静默把读者送进中文文档")
        return 0

    print("❌ 英文文档语言一致性：发现 %d 处问题\n" % len(findings))
    for kind, rel, line, msg in findings:
        where = "%s:%d" % (rel, line) if line else rel
        print("  [%s] `%s` %s" % (kind, where, msg))
    print()
    print("📌 **英文读者点进一屏看不懂的中文 → 掉头走**（漏斗流失点）。")
    print("✅ 修法（三选一）：")
    print("   ① 链接文字里标出语言 → `[完整文档（中文）](docs/Home.md)`")
    print("   ② 指向英文文档 → `X.en.md`")
    print("   ③ 语言切换器写成**真链接** → `[中文文档](README.md)`")
    return 1


if __name__ == "__main__":
    sys.exit(main())
