#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""实拉 GitHub API，按**正确判据**刷新 `docs/.awaiting-reply`（谁在等回复的真相来源）。

📌 **为什么单独一个脚本**（照抄 `sync-repo-features.py` 的分工）：

   规则 99：**宁可漏报不要误报**。判据一旦联网就会踩三个坑：

   | 坑 | 后果 |
   |---|---|
   | 匿名 API 只有 60 次/小时 | CI 上必然限流 → 误报 |
   | 本地跑和 CI 跑结果可能不一致 | 「本地绿、CI 红」 |
   | 网络抖动 | 随机红 → 逼人放松闸门 |

   → 所以：**联网的那一步由本脚本干（人显式触发）**，
     判据（`check-awaiting-reply.py`，第 94 道）只读本地文件 → 永不 flaky。

📌 **本脚本要解决的真缺陷**（2026-12-23 实测，Day 18）：

   `GROWTH-PLAN.md` 里那句「15 个 issue 全部有维护者回复」用的是**错判据**：

   | 判据 | 含义 | 结果 |
   |---|---|---|
   | ❌ 错 | 「维护者**有没有回过**这个 issue」 | 维护者回过两次、访客又追问第三次 → 判成「已回复」 |
   | ✅ 对 | 「**最后一条评论**是不是访客的」 | 同上场景 → 仍是**未回复** |

   **实测后果**：issue #6 的最后一条是访客 `0911-yc` 2026-07-17 的追问，
   **等了 5 个月没人接**，而计划里写着「全部已回复」——
   **判据错，不是执行漏**。

📌 **本脚本的判据（四条形状，一条都不能少）**：

| 形状 | 条件 | `awaiting` |
|---|---|---|
| ① 有评论，最后一条是**访客** | 访客追问 → **在等** | `yes` |
| ② 有评论，最后一条是**维护者** | 维护者回完了 → 不在等 | `no` |
| ③ **无评论**，发帖人是**访客** | 开了 issue 没人回过 → **在等** | `yes` |
| ④ **无评论**，发帖人是**维护者** | 自己发的帖子（如欢迎帖） | `no` |

   📌 **③ 和 ④ 是第一版差点漏掉的形状**：只写「最后一条评论的作者」时，
   无评论的目标没有 `last_author` → 判据会崩。必须按发帖人兜底。

📌 **为什么「访客」不能只认 collaborator 名单**（Day 18/19 记下的未定型问题，本轮定型）：

   实测协作者只有 `nplszfl` 一个，但**外部 PR #17 的作者 `p-w` 不是协作者**，
   却真的提了 PR → 「协作者名单」**不是**「维护者名单」的可靠来源。
   → 正确判据 = `last_author not in maintainers`（`maintainers` 由本脚本从
   collaborators 实拉写进快照，闸门只读快照），
   **判据本身不看身份，只看「在不在维护者名单里」**。

   ⚠️ **已知能力边界（如实写）**：若有人以 collaborator 身份进来但实际不是维护者，
   快照会把他的追问判成「已回复」→ 需要人工把 `maintainers` 改对并重跑本脚本。
   判据**无法**自动分辨「谁算维护者」。

📌 **什么时候要跑它**：
   有人**新发了 issue / PR / Discussion**，或**任何一条评论被追加**之后
   → 否则第 94 道闸门拿的是过期快照（与 `.repo-features` /
   `.hosted-surface-claims` / `.repo-homepage` 同性质）。

用法：
    python3 scripts/sync-awaiting-reply.py                 # 只读预览（不写文件）
    python3 scripts/sync-awaiting-reply.py --write         # 刷新 docs/.awaiting-reply
    python3 scripts/sync-awaiting-reply.py --write --repo OWNER/REPO
"""

from __future__ import annotations

import datetime
import json
import os
import subprocess
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SNAPSHOT = os.path.join(REPO_ROOT, "docs", ".awaiting-reply")

DEFAULT_REPO = "nplszfl/OmniTradeERP"

# 📌 **分页上限**（诚实标注能力边界）：每个集合一次拉 100 条。
#    本仓库实测 open issue 13 / open PR 0 / Discussions 3，远低于上限；
#    若哪天超过 100 条，**本脚本会静默漏掉**（totalCount 会照实打印，
#    看到 totalCount > 拉到的条数就必须先扩分页再信这份快照）。
PAGE_SIZE = 100

QUERY = """
query($owner: String!, $name: String!, $page: Int!) {
  repository(owner: $owner, name: $name) {
    issues(first: $page, states: OPEN, orderBy: {field: CREATED_AT, direction: ASC}) {
      totalCount
      nodes {
        number title
        author { login }
        createdAt
        comments(last: 1) { totalCount nodes { author { login } createdAt } }
      }
    }
    pullRequests(first: $page, states: OPEN, orderBy: {field: CREATED_AT, direction: ASC}) {
      totalCount
      nodes {
        number title
        author { login }
        createdAt
        comments(last: 1) { totalCount nodes { author { login } createdAt } }
      }
    }
    discussions(first: $page, orderBy: {field: CREATED_AT, direction: ASC}) {
      totalCount
      nodes {
        number title
        author { login }
        createdAt
        comments(last: 1) { totalCount nodes { author { login } createdAt } }
      }
    }
  }
}
"""


def gh(args):
    """跑 `gh`，返回 stdout。失败抛 CalledProcessError。"""
    return subprocess.check_output(
        ["gh"] + args, text=True, stderr=subprocess.PIPE,
    )


def fetch(repo: str) -> dict:
    owner, name = repo.split("/", 1)
    out = gh([
        "api", "graphql",
        "-f", "query=" + QUERY,
        "-f", "owner=" + owner,
        "-f", "name=" + name,
        "-F", "page=%d" % PAGE_SIZE,
    ])
    return json.loads(out)["data"]["repository"]


def fetch_maintainers(repo: str) -> list:
    """协作者名单（**只认有 push 权限的** —— 能合 PR 的人才算维护者）。

    📌 为什么不用 `collaborators` 全量：只读协作者（pull）**没有**维护职责，
    把他们算进维护者 → 他们的追问会被判成「已回复」→ **漏报**。
    """
    out = gh(["api", "repos/%s/collaborators" % repo, "--paginate"])
    people = json.loads(out)
    return sorted(
        p["login"] for p in people
        if (p.get("permissions") or {}).get("push")
    )


def classify(node: dict, maintainers: set, kind: str) -> dict:
    """按**正确判据**算一条目标的 `awaiting`。

    📌 **判据只看「最后一条评论是谁的」，不看「维护者有没有回过」** ——
       后者正是 Day 18 把 #6 判成「已回复」的错判据。
    """
    author = (node.get("author") or {}).get("login") or ""
    comments = node.get("comments") or {}
    total = comments.get("totalCount") or 0
    last_nodes = comments.get("nodes") or []

    if last_nodes:
        # 🔴 **必须按 createdAt 取最新一条，不能写 `nodes[0]`**（实测踩到）：
        #    本脚本的 GraphQL 查的是 `comments(last: 1)` → `nodes` 里只有最新一条，
        #    所以 `nodes[0]` **碰巧**是对的。
        #    → 谁把查询改成 `first: 1`（或改成拉全量），`nodes[0]` 就变成**最旧**那条
        #      → 判据整体反转（维护者回完了也判成「在等」、访客在等反被判成「已回」）
        #      → **静默假绿**，而且没有任何报错。
        #    ✅ 修法 = 不依赖查询顺序，按 createdAt 显式取最新。
        newest = max(
            last_nodes,
            key=lambda c: (c.get("createdAt") or ""),
        )
        last_author = (newest.get("author") or {}).get("login") or ""
        last_at = (newest.get("createdAt") or "")[:10]
    else:
        last_author = ""
        last_at = ""

    # ①/②：有评论 → 看最后一条是谁的；③④：无评论 → 兜底看发帖人
    if last_author:
        awaiting = last_author not in maintainers
    else:
        awaiting = author not in maintainers

    return {
        "surface": "%s/%s" % (kind, node["number"]),
        "title": node.get("title") or "",
        "author": author,
        "last_author": last_author,
        "last_at": last_at,
        "comments": total,
        "awaiting": awaiting,
    }


def render(entries, maintainers, repo: str) -> str:
    header = (
        "# 谁在等回复（机器可读真相来源）—— 第 94 道闸门 `check-awaiting-reply.py` 的判据依据\n"
        "#\n"
        "# 📌 **本文件由 `scripts/sync-awaiting-reply.py` 自动生成** —— 请勿手工编辑整份文件。\n"
        "# 📌 有人新发 issue / PR / Discussion，或任何一条评论被追加之后，跑一次：\n"
        "#    `python3 scripts/sync-awaiting-reply.py --write`\n"
        "#\n"
        "# 📌 **判据（2026-12-23 Day 18 实测踩出来的错判据，本轮定型）**：\n"
        "#    ✅ 正确 = 「**最后一条评论**是不是访客的」\n"
        "#    ❌ 错误 = 「维护者**有没有回过**」（有来有回的对话里两者结果相反）\n"
        "#    → 错判据把 issue #6 判成「已回复」，而访客 2026-07-17 的追问**等了 5 个月**。\n"
        "#\n"
        "# ── 格式 ───────────────────────────────────────────────────────────────\n"
        "#   maintainers = <login>,<login>          # 有 push 权限的协作者（实拉）\n"
        "#   synced_at   = <YYYY-MM-DD>             # 本快照的实拉日期（闸门只提示，不过期不报红）\n"
        "#   <kind>/<number> | author = <login> | last_author = <login|-> | last_at = <YYYY-MM-DD|->\n"
        "#                    | comments = <n> | awaiting = yes|no\n"
        "#\n"
        "#   kind = issue | pr | discussion\n"
        "#   `last_author = -` 表示**没有任何评论**（此时按 `author` 兜底判 awaiting）\n"
        "#\n"
        "# 📌 **`synced_at` 只用于提示，绝不因为「过期」报红** —— 见闸门 docstring 的\n"
        "#    「为什么不做新鲜度断言」：按日期判红 = 没人改代码 CI 也会红 = 时间炸弹。\n"
        "#\n"
        "# 📌 **能力边界（如实写）**：\n"
        "#    1. 本快照**不会自动跟上** GitHub 上的变化 —— 判据不联网（规则 99）。\n"
        "#    2. 「谁算维护者」由本脚本从 collaborators（push 权限）实拉；\n"
        "#       外部 PR #17 的作者 `p-w` **不是**协作者 → 他的追问会正确判成「在等」。\n"
        "#       若有人以协作者身份进来但不该算维护者，需人工改 `maintainers` 并重跑。\n"
        "#    3. 每次最多拉 %d 条（见脚本 PAGE_SIZE）—— 超过会静默漏，\n"
        "#       以 `totalCount` 实测值为准。\n"
        "#\n"
        % PAGE_SIZE
    )
    lines = [header]
    lines.append("\n# ── 维护者名单（实拉自 collaborators，push 权限）────────────────────────\n")
    lines.append("maintainers = %s\n" % ",".join(maintainers))
    lines.append("synced_at = %s\n" % datetime.date.today().isoformat())
    lines.append("\n# ── 登记项（%s）────────────────────────────────────────────\n" % repo)
    for e in entries:
        lines.append(
            "%s | author = %s | last_author = %s | last_at = %s | comments = %d | awaiting = %s\n"
            % (
                e["surface"],
                e["author"] or "-",
                e["last_author"] or "-",
                e["last_at"] or "-",
                e["comments"],
                "yes" if e["awaiting"] else "no",
            )
        )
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
        data = fetch(repo)
        maintainers = fetch_maintainers(repo)
    except subprocess.CalledProcessError as e:
        print("❌ 拉取失败：%s" % (e.stderr or "").strip()[:300])
        print("   → 确认 `gh` 已登录且有访问权限：`gh auth status`")
        return 1
    except FileNotFoundError:
        print("❌ 找不到 `gh` CLI —— 本脚本依赖它（复用已登录的凭据）")
        return 1
    except (ValueError, KeyError) as e:
        print("❌ GitHub 返回的数据结构变了：%s" % e)
        return 1

    mset = set(maintainers)
    entries = []
    for key, kind in (("issues", "issue"), ("pullRequests", "pr"), ("discussions", "discussion")):
        coll = data.get(key) or {}
        total = coll.get("totalCount") or 0
        nodes = coll.get("nodes") or []
        print("  %-12s total=%-4d 拉到=%d" % (key, total, len(nodes)))
        if total > len(nodes):
            print("    🔴 **分页不足**：totalCount %d > 拉到 %d → 快照会漏！"
                  " 先扩 `PAGE_SIZE` 再信这份快照。" % (total, len(nodes)))
        for node in nodes:
            entries.append(classify(node, mset, kind))

    waiting = [e for e in entries if e["awaiting"]]
    print("\n维护者（push 权限）：%s" % (", ".join(maintainers) or "（空 → 判据会瞎！）"))
    print("共 %d 个开放目标，其中 **%d 个有人在等回复**：" % (len(entries), len(waiting)))
    for e in waiting:
        print("  🔴 %-16s 最后一条=%s@%s（%d 条评论）  %s"
              % (e["surface"], e["last_author"] or "（无评论，发帖人 %s）" % e["author"],
                 e["last_at"] or "-", e["comments"], e["title"][:40]))

    if not write:
        print("\nℹ️ 这是只读预览。加 `--write` 才会写进 docs/.awaiting-reply。")
        return 0

    with open(SNAPSHOT, "w", encoding="utf-8") as f:
        f.write(render(entries, maintainers, repo))
    print("\n✅ 已刷新：docs/.awaiting-reply")
    print("   接着跑第 94 道闸门核对：")
    print("   python3 scripts/check-awaiting-reply.py --verbose")
    return 0


if __name__ == "__main__":
    sys.exit(main())
