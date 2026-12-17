#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 90 道闸门：Release notes 不许硬编码 —— 发版正文必须由真实 commit 生成。

📌 **为什么需要这道闸门**（2026-12-17 实测踩出来的真缺陷）：

`release.yml` 的「Generate Release Notes」步骤把更新内容**硬编码**成三行：

```yaml
echo "### 更新内容"
echo "- 完善平台API对接"
echo "- 添加单元测试"
echo "- 添加CI/CD自动化"
```

这三行**写死在 workflow 里**（2026-12-17 实测 `release.yml`）。而仓库早就变了：

| Release 正文宣称 | 2026-12-17 实测 | 判定 |
|---|---|---|
| 「完善平台API对接」 | `EbayOrderSync` / `LazadaOrderSync` / `TiktokOrderSync` 的 4 个同步方法**全是 `throw notImplemented(...)`** | ❌ **谎报**（Day 10 第 88 道闸门刚在 README 里拆掉同一句） |
| 「添加单元测试」 | 1157 个 `@Test` 确实在 | 🟡 属实但**无信息量**（每个版本都这句） |
| 「添加CI/CD自动化」 | 89 道闸门 + 3 个 workflow 确实在 | 🟡 同上 |

📌 **实测范围（别把话说大 —— 2026-12-17 逐个 `gh release view` 核过）**：

| Release | 正文来源 | 含「完善平台API对接」？ |
|---|---|---|
| v1.5.0（2026-05-08） | **手写**（`## 🎉 OmniTrade ERP v1.5.0 发布！` + 功能清单） | ❌ 不含 |
| v1.6.0（2026-11-28） | **手写**（`# 🚀 v1.6.0 — 开源可及性版` + 259 commit 说明） | ❌ 不含 |
| v1.7.0（2026-12-04） | **workflow 生成的硬编码三行**（正文全长仅 343 字节） | ✅ 含 |

→ 所以**受害的是 v1.7.0 这一个版本**，不是「三个版本逐字相同」。
   v1.5.0 / v1.6.0 是**手工写的正文**（发布时没走这个 workflow，或事后改过）。
   **本闸门不依赖对历史 Release 的猜测** —— 判据只读 `release.yml` 本身。

🔴 **为什么这是转化面漏斗上的真伤口**（不只是文案问题）：

1. **v1.7.0 的 Release 页面是访客判断「这项目还在维护吗」的第一现场** ——
   而它展示的是**与仓库现状无关的三行宣传语** → 访客看到「完善平台API对接」，
   点进代码发现是 `throw notImplemented` → **「Release notes 在吹牛」**
   → 比 README 谎报更伤：Release notes 是**维护者亲手写给用户看的**。
2. **发版机制本身是「骗自己」的**：Day 10 刚花一整轮拆 README 里的
   「平台已对接」谎报，但**同一个谎报还躺在 `release.yml` 里**，
   **下一次推 tag 就会原样再发一遍** → 前一轮的修复成果被静默回滚。
3. **`fetch-depth` 陷阱会掩盖修复**：`actions/checkout@v4` 默认只拉
   **depth=1**（一个 commit）→ 就算把 notes 改成 `git log v1.7.0..HEAD`，
   在 CI 里**拿不到上一个 tag**（浅克隆里没有 tag 历史）→ `git log` 输出为空
   → **Release 正文静默变成空**（不报错、不红灯，只是「更新内容」一栏空白）。
   → 这个坑**必须在 workflow 里显式 `fetch-depth: 0`**，光改 echo 是不够的。

📌 **判据（窄，三条，都不联网 → 不会 flaky）**：

| 断言 | 内容 |
|---|---|
| **A** | `release.yml` 里**不许出现**硬编码的更新内容行（`- 完善平台API对接` / `- 添加单元测试` / `- 添加CI/CD自动化` 这类**写死**的 bullet） |
| **B** | `release.yml` 必须**真用 git 历史**生成 notes（出现 `git log` / `gh api ... releases/generate-notes` / `softprops/action-gh-release` 的 `generate_release_notes`） |
| **C** | 若用 `git log` 生成 notes，则 `actions/checkout` **必须** `fetch-depth: 0`（浅克隆拿不到上一个 tag → notes 静默为空） |

📌 **为什么不查「Release 正文里有没有具体数字」**：
那要联网调 API（`gh release view`）→ CI 里判据不稳定（规则 99：判据不联网）。
→ Release 页面发出去之后**由人工/CI 日志抽查**，本闸门只守**发版源头**。

📌 **为什么只查 `release.yml`**（scope 要窄，否则必假红）：
只有这个 workflow 会生成 Release 正文。`ci-cd.yml` / `code-quality.yml` 里的
`echo` 是日志输出，不是对外宣称 → 泛扫 `echo "- "` 会满屏假红。

📌 **反向验证**（规则 40 / 75）：
① 把 `release.yml` 的 `- 完善平台API对接` 加回去 → A 报红；
② 把 `git log` 那行删掉（退回硬编码）→ B 报红；
③ 把 `fetch-depth: 0` 删掉 → C 报红；
④ 还原 → 全绿。

用法：
    python3 scripts/check-release-notes-honesty.py          # 巡检（有问题 → exit 1）
    python3 scripts/check-release-notes-honesty.py --verbose # 打印明细
"""

from __future__ import annotations

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WF = os.path.join(ROOT, ".github", "workflows", "release.yml")

# ── A：硬编码的更新内容 bullet ──────────────────────────────────────────
# 只认「写死的 bullet」形态：`echo "- xxx"` / `echo '- xxx'`
# （换成 `echo "### 更新内容"` 这种标题行不算 —— 那是结构，不是宣称）
HARDCODED_BULLET = re.compile(r"""echo\s+["']\s*-\s+\S""")

# 历史上真实出现过的三行（用于给出更明确的报错信息）
KNOWN_FAKE = ("完善平台API对接", "添加单元测试", "添加CI/CD自动化")

# ── B：必须真用 git 历史 ────────────────────────────────────────────────
GIT_HISTORY_MARKERS = (
    "git log",                                  # 手写 git log v1.7.0..HEAD
    "generate_release_notes",                   # softprops/action-gh-release 内置
    "releases/generate-notes",                  # GitHub 官方 API
)

# ── C：fetch-depth ──────────────────────────────────────────────────────
CHECKOUT_BLOCK = re.compile(
    r"uses:\s*actions/checkout@v\d+.*?(?=\n\s*-\s+name:|\Z)", re.S
)
FETCH_DEPTH_ZERO = re.compile(r"fetch-depth:\s*0\b")


def main() -> int:
    verbose = "--verbose" in sys.argv

    if not os.path.exists(WF):
        print(f"❌ 找不到 {os.path.relpath(WF, ROOT)}")
        return 1

    with open(WF, encoding="utf-8") as f:
        text = f.read()
    lines = text.splitlines()

    problems: list[str] = []

    # ── A ───────────────────────────────────────────────────────────────
    hits = []
    for i, line in enumerate(lines, 1):
        if HARDCODED_BULLET.search(line):
            hits.append((i, line.strip()))
    for lineno, raw in hits:
        marker = ""
        for fake in KNOWN_FAKE:
            if fake in raw:
                marker = f"（**且是已知的谎报文案**「{fake}」—— 平台对接实为 `throw notImplemented`）"
                break
        problems.append(
            f"A · release.yml:{lineno} 硬编码了更新内容 bullet：{raw}{marker}\n"
            f"    → Release 正文必须由真实 commit 生成（git log / generate-notes），"
            f"不能写死"
        )

    # ── B ───────────────────────────────────────────────────────────────
    if not any(m in text for m in GIT_HISTORY_MARKERS):
        problems.append(
            "B · release.yml 里找不到任何「用 git 历史生成 notes」的写法\n"
            "    → 期望出现 `git log` / `generate_release_notes` / `releases/generate-notes` 之一\n"
            f"    → 当前只有硬编码 echo → 每个 Release 的正文都会一模一样"
        )

    # ── C ───────────────────────────────────────────────────────────────
    # 只有用 git log 生成时才要求 fetch-depth: 0
    uses_git_log = "git log" in text
    if uses_git_log:
        blocks = CHECKOUT_BLOCK.findall(text)
        if not blocks:
            problems.append("C · release.yml 用了 `git log` 但找不到 actions/checkout 步骤")
        elif not any(FETCH_DEPTH_ZERO.search(b) for b in blocks):
            problems.append(
                "C · release.yml 用了 `git log` 生成 notes，但 actions/checkout "
                "**没有** `fetch-depth: 0`\n"
                "    → 默认 depth=1 是浅克隆，**拿不到上一个 tag**\n"
                "    → `git log <上一tag>..HEAD` 会报错或输出为空\n"
                "    → Release 的「更新内容」会**静默变成空白**（不红灯、不报错）"
            )

    if problems:
        print("❌ Release notes 诚实性检查未通过：\n")
        for p in problems:
            print(f"  {p}\n")
        print(
            "✅ 修法：把「更新内容」改成由 `git log <上一tag>..HEAD --format=%s` 生成，\n"
            "   并给 actions/checkout 加 `fetch-depth: 0`（浅克隆拿不到上一个 tag）。"
        )
        return 1

    if verbose:
        print("  A · 无硬编码更新内容 bullet ✅")
        print("  B · notes 由 git 历史生成 ✅")
        if uses_git_log:
            print("  C · actions/checkout 已配 fetch-depth: 0 ✅")
    print("✅ Release notes 诚实性：正文由真实 commit 生成（无硬编码谎报）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
