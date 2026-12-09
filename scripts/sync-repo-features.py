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


def render(values: dict) -> str:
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

    print("仓库：%s" % repo)
    for key in ("discussions", "wiki", "pages", "projects", "sponsors"):
        print("  %-12s = %s" % (key, "true" if values.get(key) else "false"))

    if not write:
        print("\nℹ️ 这是只读预览。加 `--write` 才会写进 docs/.repo-features。")
        return 0

    content = render(values)
    with open(FEATURES_FILE, "w", encoding="utf-8") as f:
        f.write(content)
    print("\n✅ 已刷新：docs/.repo-features")
    print("   接着跑第 87 道闸门核对文档宣称：")
    print("   python3 scripts/check-repo-feature-claims.py --verbose")
    return 0


if __name__ == "__main__":
    sys.exit(main())
