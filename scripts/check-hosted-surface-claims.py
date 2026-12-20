#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 92 道闸门：GitHub 托管页面的**数量口径**必须与仓库事实一致（离线判据）。

📌 **为什么需要这道闸门**（2026-12-20 实测发现）：

    仓库里现有 90 道闸门，**扫描范围全部是「仓库内的文件」**
    （README / CONTRIBUTING / docs/*.md / *.java / *.yml …）。
    而 GitHub **托管**的三类页面天然不在任何闸门的范围里：

    | 页面 | 位置 | 有没有闸门管 |
    |---|---|---|
    | Discussions 帖子正文 | github.com/…/discussions/N | ❌ **完全没有** |
    | Release 页面正文 | github.com/…/releases | 🟡 第 90 道只管 `release.yml` 源头，**不管已发布的页面** |
    | 仓库简介（About） | 仓库首页右侧 | ❌ 没有（2026-12-10 靠人工发现「10+ 平台」谎报） |

    **实测后果**：欢迎帖 Discussions #16（2026-11-28 发布）写着
    「26 microservices」「**81 checks**」，而仓库实际是 **23** 个 service 模块 /
    **90** 道闸门 → **静默漂了 3 周，90 道闸门一个字都没说**。

    📌 **为什么它比「又漂一个数字」严重**：Discussions #16 是**英文访客的第一站**
    （它本身就是「start here」入口），而它的正文是**唯一一份说「81 checks」的地方** ——
    仓库内的五件套文档全都说 90 → **两份公开材料互相矛盾**。
    这和第 82 道闸门当初的病灶（英文贡献入口不在扫描范围里）是**同一个失败模式**：
    **范围外的谎报，闸门不会红；而这在外部看起来和闸门失效完全一样。**

📌 **为什么判据必须离线**（规则 99 / 第 90 道的教训）：

    这道闸门**不能联网去拉 Discussions 正文** —— 判据依赖网络 = 会 flaky，
    一旦在 CI 上因为网络抖而红，下一个人就会去「放松闸门」。
    → 改为：**仓库内维护一份「GitHub 托管页面的镜像快照」**
      （`docs/.hosted-surface-claims`），闸门只校验**这份快照里的数字**与仓库事实一致。

    📌 **快照是人工刷新的**（要用 `gh` 拉 Discussions/Release/About 正文），
    所以它**不是自动跟上真相**的 —— 这是本设计**已知的能力边界**，
    在 docstring 里写明，而不是假装它能自动发现所有托管页面漂移。
    **它守住的是「一旦把托管页面的数字写进快照，就不许再漂」**，
    守不住的是「压根没进快照的托管页面」。

📌 **判据（两条，都不依赖网络）**：

| 断言 | 内容 |
|---|---|
| **A** | 快照里任何一行声明的**微服务数**必须等于根 pom 的 service 模块数 |
| **B** | 快照里任何一行声明的**闸门数**必须等于 `scripts/check-*.py` 的实际个数 |

📌 **快照格式**（`docs/.hosted-surface-claims`，`#` 之后是备注）：

```
<surface> | <数量口径> = <数字>   # 备注
```

    例：`discussions/16 | gates = 90`

    📌 **为什么用 `|` 分隔而不是 `=` 一路到底**：同一个托管页面可能同时声明
    微服务数与闸门数（#16 就是），必须能写多行 → 行内要能区分「页面」和「口径」。

📌 **反向验证**（规则 40 / 75）：
① 把快照里的闸门数改成 81 → B 报红；
② 把微服务数改成 26 → A 报红；
③ 还原 → 全绿。

用法：
    python3 scripts/check-hosted-surface-claims.py          # 巡检（有问题 → exit 1）
    python3 scripts/check-hosted-surface-claims.py --verbose # 打印实际值
"""

from __future__ import annotations

import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

SNAPSHOT = os.path.join(REPO_ROOT, "docs", ".hosted-surface-claims")

# 行格式：<surface> | <metric> = <number>
LINE_RE = re.compile(
    r"^\s*(?P<surface>[^|#]+?)\s*\|\s*(?P<metric>[a-z_]+)\s*=\s*(?P<num>\d+)\s*$"
)

# 快照里允许的口径 → 英文/中文说明（只用于报错文案）
KNOWN_METRICS = {
    "microservices": "微服务数",
    "gates": "闸门数",
}


def read(path: str) -> str:
    with open(path, encoding="utf-8", errors="replace") as f:
        return f.read()


def actual_service_count() -> int:
    """根 pom 里 `*-service` + `erp-gateway` 的模块数（与第 82 道闸门同口径）。"""
    pom = read(os.path.join(REPO_ROOT, "pom.xml"))
    mods = [m.strip() for m in re.findall(r"<module>([^<]+)</module>", pom)]
    return len([m for m in mods if m == "erp-gateway" or m.endswith("-service")])


def actual_gate_count() -> int:
    scripts = os.path.join(REPO_ROOT, "scripts")
    return len([f for f in os.listdir(scripts)
                if f.startswith("check-") and f.endswith(".py")])


def main() -> int:
    verbose = "--verbose" in sys.argv

    services = actual_service_count()
    gates = actual_gate_count()
    truth = {"microservices": services, "gates": gates}

    if not os.path.exists(SNAPSHOT):
        # 📌 **没有快照 = 这道闸门还没生效**，不能静默绿（规则 79：假绿比没有闸门更糟）
        print("❌ 托管页面口径闸门：缺少真相来源 `%s`" % os.path.relpath(SNAPSHOT, REPO_ROOT))
        print("   → 没有快照时本闸门**无法校验任何东西**，默认报红以免假装在守。")
        print("   → 修法：按 docstring 里的格式创建该文件（把 Discussions / Release /")
        print("     About 页面里对外宣称的数字登记进去）。")
        return 1

    findings = []
    checked = 0

    for lineno, raw in enumerate(read(SNAPSHOT).split("\n"), start=1):
        line = raw.split("#", 1)[0]  # 去掉备注
        if not line.strip():
            continue
        m = LINE_RE.match(line)
        if not m:
            findings.append(
                "[格式] `docs/.hosted-surface-claims:%d` 解析不了这一行：`%s`\n"
                "        期望格式：`<surface> | <metric> = <number>`（如 `discussions/16 | gates = 90`）"
                % (lineno, raw.strip())
            )
            continue

        surface = m.group("surface").strip()
        metric = m.group("metric")
        claimed = int(m.group("num"))

        if metric not in KNOWN_METRICS:
            findings.append(
                "[未知口径] `docs/.hosted-surface-claims:%d` 的口径 `%s` 不认识"
                "（已知：%s）"
                % (lineno, metric, " / ".join(sorted(KNOWN_METRICS)))
            )
            continue

        checked += 1
        actual = truth[metric]
        if claimed != actual:
            findings.append(
                "[%s] `%s`（托管页面）声明 **%d**，但仓库实际是 **%d**"
                " → **GitHub 托管页面上的数字已漂**"
                "（闸门扫不到托管页面，必须靠这份快照登记）"
                % (KNOWN_METRICS[metric], surface, claimed, actual)
            )

    if findings:
        print("❌ 托管页面口径闸门：发现 %d 处问题\n" % len(findings))
        for f in findings:
            print("  " + f)
        print(
            "\n📌 **这类漂移和仓库内文档漂移不一样**：托管页面在 GitHub 上，"
            "所有扫文件的闸门都**天然看不见**。\n"
            "   → 修法：去那个 GitHub 页面上把数字改成实际值，"
            "**同时**更新 `docs/.hosted-surface-claims`。\n"
            "   ✅ 实际值：微服务 %d 个 / 闸门 %d 道。" % (services, gates)
        )
        return 1

    if verbose:
        print("  实际值：微服务 %d 个 / 闸门 %d 道" % (services, gates))
    print("✅ 托管页面口径：%d 处声明均与仓库一致" % checked)
    return 0


if __name__ == "__main__":
    sys.exit(main())
