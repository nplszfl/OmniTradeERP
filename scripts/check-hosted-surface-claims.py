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

📌 **判据（五条，都不依赖网络）**：

| 断言 | 内容 |
|---|---|
| **A** | 快照里任何一行声明的**微服务数**必须等于根 pom 的 service 模块数 |
| **B** | 快照里任何一行声明的**闸门数**必须等于 `scripts/check-*.py` 的实际个数 |
| **C** | 快照里任何一行声明的**表数**必须等于 `database/*.sql` 去注释后的**唯一表名**个数 |
| **D** | 快照里任何一行声明的**单元测试数**必须等于全仓 `src/test` 的 `@Test` 个数 |
| **E** | 快照里任何一行声明的**已接订单同步的平台数**必须等于 `erp-platform-service` 里**没有** `throw notImplemented(` 的 `*OrderSync` 适配器个数 |

📌 **2026-12-24 扩展（实测病灶）**：本闸门原本只有 A / B 两个口径，于是
    **Discussions #18（中文访客第一条正式帖，2026-12-04 发布）上的四处漂移全部在判据范围外**：

    | #18 原文 | 实测 | 漂了多久 |
    |---|---|---|
    | `113 张表` | **112** | 20 天 |
    | `1153 个单元测试` | **1189** | 20 天 |
    | `85 道自动化质量闸门` | **92** | 20 天 |
    | `已接平台：Amazon / eBay / Lazada / Shopee / TikTok` | **订单同步只有 Amazon / Shopee** | 20 天 |

    📌 **最后一条最严重**：README 早在 **2026-12-10** 就拆掉了这条谎报
    （`EbayOrderSync` / `LazadaOrderSync` / `TiktokOrderSync` 四个公开方法全是
    `throw notImplemented(...)`，第 88 道闸门 `check-platform-claims.py` 就是为它写的），
    **而这条托管帖一直原样留着** → 中文访客读到的「已接 5 个平台」是仓库自己已经否认的说法。
    → **这就是「范围外的谎报，闸门不会红」的第 N 次复现**（#16 的 26/81 是同一失败模式）。

    📌 **为什么不新写一道闸门**（Day 17 已确立的取舍）：新写一道 = 闸门数 92 → 93
    = 全仓数字漂移（第 82 道会红 5 处、#16 帖快照要跟着改、第 93 道按 tag 实算不受影响但
    快照也要动）→ 为三个口径付这个代价不划算。**扩判据 = 闸门数不变 = 零漂移**。

📌 **快照格式**（`docs/.hosted-surface-claims`，`#` 之后是备注）：

```
<surface> | <数量口径> = <数字>   # 备注
```

    例：`discussions/16 | gates = 90`

    📌 **为什么用 `|` 分隔而不是 `=` 一路到底**：同一个托管页面可能同时声明
    微服务数与闸门数（#16 / #18 都是），必须能写多行 → 行内要能区分「页面」和「口径」。

📌 **口径定义（必须精确到可复现，否则判据就是空的）**：

| 口径 | 定义 | 复现命令 |
|---|---|---|
| `tables` | **只数 `database/*.sql`**（不含模块内 `src/*/resources/schema.sql`），剥掉 `--` 行注释与 `/* */` 块注释后，取 `CREATE TABLE [IF NOT EXISTS] <name> (` 的**唯一表名**个数 | `python3 scripts/check-hosted-surface-claims.py --verbose` |
| `unit_tests` | 全仓 `src/test` 下 `.java` 里的 `@Test` 出现次数（与第 82 道闸门同口径） | `grep -rho "@Test" --include="*.java" */src/test ｜ wc -l` |
| `order_sync_platforms` | `erp-platform-service/src/main/java/**/impl/*OrderSync.java` 里**不含** `throw notImplemented(` 的文件数 | `grep -L "throw notImplemented(" …/impl/*OrderSync.java ｜ wc -l` |

    📌 **为什么 `tables` 要「去注释 + 唯一表名」**（实测踩到两个坑）：
    ① 注释里有 `CREATE TABLE IF NOT EXISTS` 的说明文字 → 不剥注释会多数；
    ② `t_user` / `t_role` / `product` 等 **8 张表在多个文件里重复定义**
    → 按语句数数会得到 120，与「多少张表」不是同一个口径。
    📌 **为什么必须要求表名后面紧跟 `(`**：第一版不要求括号时，
    `CREATE TABLE IF NOT EXISTS` 这种**没有表名**的片段会被正则当成表名 `if`
    （实测 5 个文件命中）→ 判据算出的是「语句数」而不是「表数」。

📌 **能力边界（写在这里而不是假装没有）**：
    **E 只管「几个平台真接了订单同步」，管不住「页面把平台名写成什么」**
    —— 快照登记的是**数字**，页面上的**名单**是否与数字一致靠人工核对。
    与第 93 道「没进镜像的页面守不住」同性质。

📌 **反向验证**（规则 40 / 75）：
① 把快照里的闸门数改成 81 → B 报红；
② 把微服务数改成 26 → A 报红；
③ 把表数改成 113 → C 报红；
④ 把单元测试数改成 1153 → D 报红；
⑤ 把已接订单同步平台数改成 5 → E 报红；
⑥ 还原 → 全绿。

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
# 📌 **口径名必须能进 `[a-z_]+`**（LINE_RE 的 metric 约束）—— 新增口径时注意别写连字符。
KNOWN_METRICS = {
    "microservices": "微服务数",
    "gates": "闸门数",
    "tables": "数据库表数",
    "unit_tests": "单元测试数（@Test）",
    "order_sync_platforms": "已接订单同步的平台数",
}

# 📌 `tables` 的判据正则 —— **表名后面必须紧跟 `(`**。
#
# 🔴 **为什么必须要求括号**（2026-12-24 实测踩到）：第一版只写
#    `CREATE\s+TABLE\s+(?:IF\s+NOT\s+EXISTS\s+)?[`"]?([A-Za-z_]\w*)`，
#    于是 SQL 注释里那句说明文字「`CREATE TABLE IF NOT EXISTS` 不会改已存在的表」
#    被匹配成表名 **`if`**（实测 5 个文件命中）→ 判据算的是「语句数」而不是「表数」。
#    → 要求 `\s*\(` 收尾，`if` 后面跟的是「不会改…」而不是 `(` → 不再误命中。
CREATE_TABLE_RE = re.compile(
    r"CREATE\s+TABLE\s+(?:IF\s+NOT\s+EXISTS\s+)?[`\"]?([A-Za-z_][A-Za-z0-9_]*)[`\"]?\s*\(",
    re.I,
)

# 📌 平台适配器所在目录（只认 `impl/` 下的 `*OrderSync.java`）
ORDER_SYNC_DIR = os.path.join(
    REPO_ROOT, "erp-platform-service", "src", "main", "java",
    "com", "crossborder", "erp", "platform", "impl",
)


def read(path: str) -> str:
    with open(path, encoding="utf-8", errors="replace") as f:
        return f.read()


def strip_sql_comments(text: str) -> str:
    """剥掉 `/* */` 块注释与 `--` 行注释。

    📌 **不剥注释会多数**：注释里有「`CREATE TABLE IF NOT EXISTS` 不会改已存在的表」
    这类说明文字（实测 `ai-assistant-service.sql` / `pricing-service.sql` /
    `social-commerce-service.sql` / `inventory-prediction-service.sql` 都有）。
    """
    text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
    out = []
    for line in text.split("\n"):
        i = line.find("--")
        if i != -1:
            line = line[:i]
        out.append(line)
    return "\n".join(out)


def actual_service_count() -> int:
    """根 pom 里 `*-service` + `erp-gateway` 的模块数（与第 82 道闸门同口径）。"""
    pom = read(os.path.join(REPO_ROOT, "pom.xml"))
    mods = [m.strip() for m in re.findall(r"<module>([^<]+)</module>", pom)]
    return len([m for m in mods if m == "erp-gateway" or m.endswith("-service")])


def actual_gate_count() -> int:
    scripts = os.path.join(REPO_ROOT, "scripts")
    return len([f for f in os.listdir(scripts)
                if f.startswith("check-") and f.endswith(".py")])


def actual_table_count() -> int:
    """`database/*.sql` 去注释后的**唯一表名**个数。

    📌 **只数 `database/` 目录**（不含模块内 `src/*/resources/schema.sql`）——
    「仓库建了多少张表」在对外宣称时的口径是 `database/` 那套 DDL。
    📌 **按唯一表名去重**：`t_user` / `t_role` / `product` 等 8 张表在多个文件里
    重复定义 → 按语句数数是 120，与「多少张表」不是同一个口径。
    """
    db_dir = os.path.join(REPO_ROOT, "database")
    if not os.path.isdir(db_dir):
        return 0
    names = set()
    for fn in sorted(os.listdir(db_dir)):
        if not fn.endswith(".sql"):
            continue
        text = strip_sql_comments(read(os.path.join(db_dir, fn)))
        for m in CREATE_TABLE_RE.finditer(text):
            names.add(m.group(1).lower())
    return len(names)


def actual_unit_test_count() -> int:
    """全仓 `src/test` 的 `@Test` 个数（与第 82 道闸门 `actual_test_count()` 同口径）。"""
    total = 0
    for dirpath, dirnames, filenames in os.walk(REPO_ROOT):
        dirnames[:] = [d for d in dirnames
                       if d not in ("target", "node_modules", ".git", "dist", ".idea")]
        if "/src/test" not in dirpath.replace(os.sep, "/"):
            continue
        for fn in filenames:
            if not fn.endswith(".java"):
                continue
            total += read(os.path.join(dirpath, fn)).count("@Test")
    return total


def actual_order_sync_platform_count() -> int:
    """**真接了订单同步**的平台适配器个数。

    📌 判据 = `impl/*OrderSync.java` 里**不含** `throw notImplemented(` 的文件数。
    实测：Amazon / Shopee = 0 处（真实现）；eBay / Lazada / TikTok 各 5 处（空壳）。
    """
    if not os.path.isdir(ORDER_SYNC_DIR):
        return 0
    real = 0
    for fn in sorted(os.listdir(ORDER_SYNC_DIR)):
        if not (fn.endswith("OrderSync.java")):
            continue
        if "throw notImplemented(" not in read(os.path.join(ORDER_SYNC_DIR, fn)):
            real += 1
    return real


def main() -> int:
    verbose = "--verbose" in sys.argv

    services = actual_service_count()
    gates = actual_gate_count()
    truth = {
        "microservices": services,
        "gates": gates,
        "tables": actual_table_count(),
        "unit_tests": actual_unit_test_count(),
        "order_sync_platforms": actual_order_sync_platform_count(),
    }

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
            "   ✅ 实际值：%s。" % " / ".join(
                "%s %d" % (KNOWN_METRICS[k], truth[k])
                for k in ("microservices", "gates", "tables",
                          "unit_tests", "order_sync_platforms")
            )
        )
        return 1

    if verbose:
        print("  实际值：%s" % " / ".join(
            "%s %d" % (KNOWN_METRICS[k], truth[k])
            for k in ("microservices", "gates", "tables",
                      "unit_tests", "order_sync_platforms")
        ))
    print("✅ 托管页面口径：%d 处声明均与仓库一致" % checked)
    return 0


if __name__ == "__main__":
    sys.exit(main())
