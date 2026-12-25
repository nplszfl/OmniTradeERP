#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""实拉 GitHub API，刷新 `docs/.repo-features`（仓库级功能开关的机器可读真相来源）。

📌 **为什么单独一个脚本**（而不是让第 87 道闸门自己联网）：

   规则 99：**宁可漏报不要误报**。判据一旦联网就会踩三个坑：
   | 坑 | 后果 |
   |---|---|
   | 匿名 API 只有 60 次/小时 | CI 上必然限流 → 误报 |
   | 本地跑和 CI 跑结果可能不一致 | 「本地绿、CI 红」 |
   | 网络抖动 | 随机红 → 逼人放松闸门 |

   → 所以：**联网的那一步由本脚本干（人/CI 显式触发），
     判据（`check-repo-feature-claims.py`）只读本地文件 → 永不 flaky**。

📌 **什么时候要跑它**：

   仓库级功能（Discussions / Wiki / Pages / Projects / Sponsors）**新增或关闭之后**。
   → 这跟 `docs/.allowed-domains` / `docs/.disabled-endpoints` 是同一类「仓库级真相来源文件」。

用法：
    python3 scripts/sync-repo-features.py                 # 打印当前状态（不写文件）
    python3 scripts/sync-repo-features.py --write         # 刷新 docs/.repo-features
    python3 scripts/sync-repo-features.py --write --repo OWNER/REPO
"""

from __future__ import annotations

import json
import os
import subprocess
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FEATURES_FILE = os.path.join(REPO_ROOT, "docs", ".repo-features")

DEFAULT_REPO = "nplszfl/OmniTradeERP"

# API 字段名 → 真相来源文件里的 key
FIELDS = [
    ("has_discussions", "discussions"),
    ("has_wiki", "wiki"),
    ("has_pages", "pages"),
    ("has_projects", "projects"),
    ("has_sponsors", "sponsors"),
]


def gh_api_json(repo: str) -> dict:
    """用 `gh` CLI 拉仓库元信息（复用已登录的 `gh`，不自己管 token）。"""
    out = subprocess.check_output(
        ["gh", "api", "repos/" + repo],
        text=True, stderr=subprocess.PIPE,
    )
    return json.loads(out)


def gh_graphql_counts(repo: str) -> dict:
    """用 GraphQL 实拉「开了的功能里到底有没有内容」。

    📌 **为什么必须单独拉**（2026-12-25 实测踩出来的缺口）：
       REST 的 `has_projects` / `has_discussions` 只告诉你**开关**，
       不告诉你**里面有没有东西** → 「开了但没内容」这一类缺口
       （侧边栏挂着入口、点进去是空的）在**所有闸门之外**，
       实测从 2026-12-22 记录到 2026-12-25 修了，**拖了 3 天没有任何红灯**。
    """
    owner, name = repo.split("/", 1)
    q = ('{ repository(owner:"%s", name:"%s") {'
         ' projectsV2 { totalCount }'
         ' discussions { totalCount }'
         ' } }' % (owner, name))
    out = subprocess.check_output(
        ["gh", "api", "graphql", "-f", "query=" + q],
        text=True, stderr=subprocess.PIPE,
    )
    data = json.loads(out).get("data", {}).get("repository", {}) or {}
    return {
        "projects_items": int((data.get("projectsV2") or {}).get("totalCount") or 0),
        "discussions_count": int((data.get("discussions") or {}).get("totalCount") or 0),
    }


def render(values: dict, counts: dict = None) -> str:
    header = (
        "# 仓库级功能开关（机器可读真相来源）—— 第 87 道闸门 `check-repo-feature-claims.py` 的判据依据\n"
        "#\n"
        "# 📌 **本文件由 `scripts/sync-repo-features.py` 自动生成** —— 请勿手工编辑整份文件。\n"
        "# 📌 改完仓库级功能（Discussions / Wiki / Pages / Projects / Sponsors）之后，\n"
        "#    跑一次：`python3 scripts/sync-repo-features.py --write`\n"
        "#\n"
        "# ── 格式 ───────────────────────────────────────────────────────────────\n"
        "#   <key> = <true|false>        # 一行一个，# 之后是备注\n"
        "#\n"
        "#   key 取 GitHub API 的字段名（小写）：discussions / wiki / pages / projects / sponsors\n"
        "#\n"
    )
    lines = [header]
    notes = {
        "discussions": "GitHub Discussions 开关",
        "wiki": "仓库级 Wiki 开关（开了但**可能一个页面都没有** → 别对外承诺里面有内容）",
        "pages": "GitHub Pages 开关（关着 → 文档只放仓库 docs/ 目录）",
        "projects": "Projects 开关",
        "sponsors": "Sponsors 开关",
    }
    for key in ("discussions", "wiki", "pages", "projects", "sponsors"):
        if key not in values:
            continue
        lines.append("%s = %-5s # %s\n"
                     % (key, "true" if values[key] else "false", notes.get(key, "")))

    # 📌 **内容计数**（2026-12-25 新增）：开关 = true 但计数 = 0 = 「开了但没内容」
    #    → 侧边栏挂着入口、点进去是空的 → 「半成品」印象（与 2026-12-22 的空 Wiki 同性质）。
    #    ⚠️ **计数写进快照，判据不联网**（规则 99）—— 与 `.repo-features` 本身同性质。
    if counts:
        lines.append(
            "#\n"
            "# 📌 **内容计数**（2026-12-25 新增）：\n"
            "#    开关 = true 但计数 = 0 → 侧边栏挂着入口、点进去是空的\n"
            "#    → 与 2026-12-22 修掉的「空 Wiki」完全同性质。\n"
            "#    ⚠️ 计数是**快照**，改了 GitHub 上的内容之后要重跑本脚本。\n"
            "#    📌 key 含义：projects_items = 仓库下 projectsV2 看板数；\n"
            "#       discussions_count = Discussions 帖子数。\n"
        )
        for key in ("projects_items", "discussions_count"):
            if key not in counts:
                continue
            lines.append("%s = %d\n" % (key, counts[key]))
    return "".join(lines)


def main() -> int:
    args = sys.argv[1:]
    write = "--write" in args
    repo = DEFAULT_REPO
    if "--repo" in args:
        i = args.index("--repo")
        if i + 1 >= len(args):
            print("❌ --repo 后面要跟 OWNER/REPO")
            return 2
        repo = args[i + 1]

    try:
        data = gh_api_json(repo)
    except subprocess.CalledProcessError as e:
        print("❌ 拉取仓库元信息失败：%s" % e.stderr.strip()[:300])
        print("   → 确认 `gh` 已登录且有访问权限：`gh auth status`")
        return 1
    except FileNotFoundError:
        print("❌ 找不到 `gh` CLI —— 本脚本依赖它（复用已登录的凭据）")
        return 1

    values = {}
    for api_field, key in FIELDS:
        val = data.get(api_field)
        # has_sponsors 只有在开启赞助时才是 True；未开启时 API 可能返回 False 或 None
        values[key] = bool(val)

    # 📌 **内容计数**（2026-12-25 新增）—— 拉失败**不致命**：
    #    计数缺失只是「判据变瞎」，不该让整个刷新失败（规则 99：宁可漏报不要误报）。
    counts = None
    try:
        counts = gh_graphql_counts(repo)
    except (subprocess.CalledProcessError, FileNotFoundError, ValueError) as e:
        print("⚠️ 拉内容计数失败（快照里将**没有计数** → 第 87 道闸门的 H 判据会红）：%s"
              % str(e)[:200])

    print("仓库：%s" % repo)
    for key in ("discussions", "wiki", "pages", "projects", "sponsors"):
        print("  %-12s = %s" % (key, "true" if values.get(key) else "false"))
    if counts:
        for key in ("projects_items", "discussions_count"):
            print("  %-18s = %d" % (key, counts.get(key, 0)))

    if not write:
        print("\nℹ️ 这是只读预览。加 `--write` 才会写进 docs/.repo-features。")
        return 0

    content = render(values, counts)
    with open(FEATURES_FILE, "w", encoding="utf-8") as f:
        f.write(content)
    print("\n✅ 已刷新：docs/.repo-features")
    print("   接着跑第 87 道闸门核对文档宣称：")
    print("   python3 scripts/check-repo-feature-claims.py --verbose")
    return 0


if __name__ == "__main__":
    sys.exit(main())
