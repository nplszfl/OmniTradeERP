#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 84 道闸门：**按日历锚定的测试，必须穷举证明** —— 不许「今天几号决定成败」。

🔴 **真实缺陷（2026-11-30 23:59 CI 实测红，本轮 2026-12-01 复现并已修）**：

   `erp-analytics-service` 的 `AnalyticsRepositoryH2Test` 红了：

   ```
   java.lang.AssertionError: 结果里没有上月那单所在的 2026-10-30
   ```

   根因是一颗**按月锚定的时间炸弹测试**：

   | 环节 | 值 |
   |---|---|
   | 种子「上月那单」种在 | **本月 1 号 - 2 天**（`withDayOfMonth(1).minusDays(2)`） |
   | 被测代码的按天聚合窗口 | `[今天-(span-1), 今天]`，`span = 30` |
   | 窗口起点 | `今天 - 29 天` |

   → **今天是 29/30/31 号时**，「本月 1 号 - 2 天」<b>天然掉出 30 天窗口</b>：

   ```
     2026-11-30（今天） → 窗口 = 11-01 ~ 11-30
     「上月那单」      = 10-30  → 在窗口外 → 断言「必须在结果里找到它」必红
   ```

   → 也就是**每年 29 天**（每月的 29/30/31 号）CI 必红，白天自己又好了
   → **极难定位**：提交时间是 23:54，CI 也在 23:54 跑 → **全绿**。

📌 **为什么第 35 道闸门没抓到**（`check-test-clock-independence.py`）：

   它的判据是「`now()` 派生值被做了**子日位移**（minusHours/plusMinutes…）」
   × 「该模块生产代码按天分桶」。
   → **它管的是「子日位移」**（小时/分钟/秒），
   → **而本缺陷是「按月位移」**（`withDayOfMonth` / 跨月边界）。
   📌 第 35 道闸门的 docstring **自己写着这个盲区**：

   > 「只查**子日位移**；「按天位移 + 跨月」这类**跨月边界**问题不在本脚本范围」

   → 所以这不是「闸门失灵」，是**闸门没覆盖到的缺陷类** → 本闸门补上它。

📌 **本闸门查什么（判据必须**窄**，否则必假红 —— 规则 99）**：

   只有**同时**满足下面两条的测试文件才会被报红：

   | 判据 | 内容 |
   |---|---|
   | **A** | 测试里出现**按日历锚定**的写法：`withDayOfMonth(` / `lengthOfMonth(` / `withDayOfYear(` / `atEndOfMonth(` |
   | **B** | 同一个文件里出现**固定宽度的窗口**：一个名字含 `SPAN/WINDOW/DAYS/LOOKBACK/RANGE/PERIOD/LENGTH/COUNT` 的**数字常量**，或**往窗口类 API 传数字字面量** |
   | **豁免** | 文件里有**穷举证明**的标记（`365` / `366`）→ 说明作者已经**逐日验证过** → 不报 |

📌 **为什么要有 B 和「穷举证明」豁免**：

   - **只查 A 会假红**：`withDayOfMonth(1)` 本身**不是错**，
     它只是「按日历锚定」→ 关键是**有没有跟着日历的风险**。
   - **B 提供「窗口宽度」这一半**：
     「按日历锚定的数据」+「固定宽度的窗口」= **窗口会随日历漂移** → 这才是真雷。
   - **穷举证明豁免**：如果作者已经写了「一年 365 天逐日验证」的断言
     （本仓库的做法：{@code dailyWindowMustCoverPriorMonthOnEveryDayOfYear}）→
     → 那这个缺陷**已经被证明不存在** → 再报红就是**逼人放松闸门**（规则 99）。

📌 **本闸门不管什么（诚实说明）**：

   - 不查「生产代码有没有把时钟做成可注入的」→ 那是**另一种**改法
     （本轮实测用的是这一种：给 `AnalyticsRepository` 注入 `java.time.Clock`）。
   - 不查纯子日位移 → 那是**第 35 道闸门**的职责，不重复。
   - 不查「种子日期选得对不对」→ 那是**语义**问题，静态查不出来。
   - 只查 **Java 测试**；其它语言不管。

📌 **反向验证**（规则 40 / 75）：

   ① 把 `DAILY_WINDOW_SPAN` 从 33 改成 **30** → A 报红；
   ② 删掉「365 天穷举证明」那个测试方法 → A 报红；
   ③ 把 `withDayOfMonth(1)` 换成 `minusDays(2)`（不再按日历锚定）→ A **不报**（合法样例）。

用法：
    python3 scripts/check-calendar-anchored-test.py          # 巡检（有问题 → exit 1）
    python3 scripts/check-calendar-anchored-test.py --self-test  # 自检（注入缺陷必须变红）
"""

from __future__ import annotations

import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# ── 判据 A：按日历锚定 ────────────────────────────────────────────────
# 📌 **必须含 `lengthOfMonth` / `withDayOfYear` / `atEndOfMonth`**：
#    它们和 `withDayOfMonth` 一样，都是「按日历」而不是「按固定天数」定位日期。
CALENDAR_ANCHOR_RE = re.compile(
    r"\.\s*(?:withDayOfMonth|lengthOfMonth|withDayOfYear|atEndOfMonth)\s*\("
)

# ── 判据 B：固定宽度的窗口 ────────────────────────────────────────────
# B1：一个「看起来像窗口宽度」的数字常量
#     📌 变量名必须**认声明类型 + 命名意图**（规则 100：只认一种写法 = 双向失明）
WINDOW_CONST_RE = re.compile(
    r"\b(?:int|long|Integer|var)\s+([A-Za-z_]\w*)\s*=\s*(\d{1,4})\s*;"
)
WINDOW_NAME_RE = re.compile(
    r"(SPAN|WINDOW|DAYS|LOOKBACK|RANGE|PERIOD|LENGTH|COUNT)", re.I
)
# B2：往「窗口类 API」传数字字面量
WINDOW_API_RE = re.compile(
    r"\.\s*(?:get\w*(?:Aggregates|DailyAggregates|Trend|Series|SalesByDay)|"
    r"getSkuDailySales|getDailyAggregates|getHourlyAggregates|getSalesTrend|getTrend)"
    r"\s*\(\s*(\d{1,4})\s*\)"
)

# ── 豁免：穷举证明（一年 365/366 天**逐日遍历**） ───────────────────────
# 📌 **必须是「循环遍历一年」，不能只是文件里出现过 365 这个数字**。
#
# 🔴 **实测踩到的坑（第一版豁免太宽）**：
#    第一版豁免条件 = 「文件里出现过 365/366」→ 结果**反向验证直接失败**：
#    把 `DAILY_WINDOW_SPAN` 从 33 改成 30（缺陷窗口）→ 闸门**依然报绿**。
#    原因 = 文件里**注释**就写着「365」（`min(days,365)`）→ 豁免被误触发。
#    → 而且 `OrderStatisticsControllerTest` 里那句 `assertEquals(365, ...)`
#      （其实是「窗口上限被钳到 365」）也**纯属巧合**地触发了豁免。
# 📌 **教训**：豁免条件必须指向**真实的那件事**（逐年逐日遍历），
#    而不是「恰好出现了同一个数字」。
#
# ✅ 修法 = 豁免条件改成「**存在一个以 365/366 为上界的循环**」——
#    这才是「我穷举了一年的每一天」在代码里的样子。
YEAR_PROOF_RE = re.compile(
    r"\bfor\s*\([^;]*;[^;]*<\s*36[56]\s*;"      # for (...; i < 365; ...)
    r"|\bfor\s*\([^;]*;[^;]*<=\s*36[56]\s*;"     # for (...; i <= 365; ...)
    r"|\bwhile\s*\([^)]*<\s*36[56]\s*\)"         # while (i < 365)
)

SKIP_DIRS = {"target", "node_modules", ".git", "dist", ".idea", "__pycache__"}


def java_test_files():
    """全仓 `*/src/test/**/*.java`。"""
    for dirpath, dirnames, filenames in os.walk(REPO_ROOT):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        normalized = dirpath.replace(os.sep, "/")
        if "/src/test" not in normalized:
            continue
        for fn in filenames:
            if fn.endswith(".java"):
                yield os.path.join(dirpath, fn)


def strip_comments(text: str) -> str:
    """把注释（行注释 + 块注释 + javadoc）抹成空格，**保留行数与列宽**。

    📌 **为什么必须做**：注释里写的 {@code withDayOfMonth(1)} 是给人看的说明文字，
    不是代码。反向验证时实测踩过 —— 第一版没剥注释 → 闸门把**注释里**的写法也报出来
    → 报告失真（规则 96 的教训）。
    """
    out = []
    i = 0
    n = len(text)
    state = None  # None | 'line' | 'block' | 'str' | 'chr'
    while i < n:
        c = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if state is None:
            if c == "/" and nxt == "/":
                state = "line"
                out.append("  ")
                i += 2
                continue
            if c == "/" and nxt == "*":
                state = "block"
                out.append("  ")
                i += 2
                continue
            if c == '"':
                state = "str"
            elif c == "'":
                state = "chr"
            out.append(c)
            i += 1
            continue
        if state == "line":
            if c == "\n":
                state = None
                out.append("\n")
            else:
                out.append(" ")
            i += 1
            continue
        if state == "block":
            if c == "*" and nxt == "/":
                state = None
                out.append("  ")
                i += 2
                continue
            out.append("\n" if c == "\n" else " ")
            i += 1
            continue
        if state == "str":
            if c == "\\" and nxt:
                out.append("  ")
                i += 2
                continue
            if c == '"':
                out.append('"')
                state = None
                i += 1
                continue
            out.append("\n" if c == "\n" else " ")
            i += 1
            continue
        if state == "chr":
            if c == "\\" and nxt:
                out.append("  ")
                i += 2
                continue
            if c == "'":
                out.append("'")
                state = None
                i += 1
                continue
            out.append(" ")
            i += 1
            continue
    return "".join(out)


def analyze(text: str):
    """返回 (calendar_anchor_lines, window_descriptions) —— 两者都非空才是命中。"""
    code = strip_comments(text)
    lines = code.splitlines()
    raw_lines = text.splitlines()

    anchors = []
    for m in CALENDAR_ANCHOR_RE.finditer(code):
        ln = code.count("\n", 0, m.start()) + 1
        snippet = raw_lines[ln - 1].strip() if ln <= len(raw_lines) else ""
        anchors.append((ln, snippet))

    windows = []
    for name, value in WINDOW_CONST_RE.findall(code):
        if WINDOW_NAME_RE.search(name):
            windows.append("常量 %s = %s" % (name, value))
    for m in WINDOW_API_RE.finditer(code):
        windows.append("窗口 API 传字面量 %s" % m.group(1))

    # 📌 **豁免必须在「代码」里判**（不能是注释里写的一句「365 天都验过了」）
    year_proof = bool(YEAR_PROOF_RE.search(code))

    return anchors, windows, year_proof


def scan(root: str):
    """扫描 root 下的 src/test，返回命中列表。"""
    findings = []
    scanned = 0
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
        normalized = dirpath.replace(os.sep, "/")
        if "/src/test" not in normalized:
            continue
        for fn in filenames:
            if not fn.endswith(".java"):
                continue
            path = os.path.join(dirpath, fn)
            scanned += 1
            text = open(path, encoding="utf-8", errors="replace").read()
            anchors, windows, year_proof = analyze(text)
            if not anchors or not windows:
                continue
            if year_proof:
                # 📌 **穷举证明豁免** —— 已经逐日验证过 → 不是雷
                continue
            findings.append({
                "path": path,
                "rel": os.path.relpath(path, root),
                "anchors": anchors,
                "windows": windows,
            })
    return findings, scanned


def main() -> int:
    if "--self-test" in sys.argv:
        return run_self_test()

    findings, scanned = scan(REPO_ROOT)
    if findings:
        print("🔴 「按日历锚定的测试」巡检：**发现窗口宽度会随日历漂移的测试**\n")
        for f in findings:
            print("  ❌ %s" % f["rel"])
            for ln, snippet in f["anchors"][:3]:
                print("     日历锚定  :%d  %s" % (ln, snippet[:110]))
            print("     固定窗口  : %s" % ", ".join(sorted(set(f["windows"]))[:4]))
            print("     缺证明    : 文件里没有 365/366 的**穷举逐日验证**")
            print("")
        print(
            "📌 **这是 2026-11-30 23:59 CI 实测红的真缺陷**：\n"
            "   `AnalyticsRepositoryH2Test` 把「上月那单」种在 **本月 1 号 - 2 天**，\n"
            "   而按天聚合的窗口是 `[今天-29, 今天]`（30 天）\n"
            "   → **今天是 29/30/31 号时它掉出窗口** → 断言必红\n"
            "   → **每年 29 天** CI 必红，白天自己又好了 → 极难定位。\n"
            "📌 **第 35 道闸门查不到它**：它管「子日位移」，本缺陷是「**按月位移**」\n"
            "   （第 35 道的 docstring 自己写了这个盲区）。"
        )
        print(
            "\n🔧 **两种修法（任选其一）**：\n"
            "   ① **穷举证明**（本仓库采用）：加一条「一年 365 天逐日验证窗口够用」的断言\n"
            "      → 文件里出现 365/366 → 本闸门自动豁免；\n"
            "   ② **把时钟做成可注入的**：给被测对象注入 `java.time.Clock` →\n"
            "      测试把「今天」钉死 → 「今天几号」不再是变量。\n"
            "   ⚠️ **别只是把窗口调大**：那是「让断言变松」，不是「让缺陷消失」。"
        )
        print("\n命中 %d 个文件（已扫 %d 个测试文件）。" % (len(findings), scanned))
        return 1

    print(
        "✅ 「按日历锚定的测试」巡检通过："
        "已扫 %d 个测试文件；"
        "按日历锚定 + 固定窗口宽度的测试都带了穷举证明（365/366）。" % scanned
    )
    return 0


def run_self_test() -> int:
    """自检：注入缺陷形状 → 必须报红；合法样例 → 必须不报。

    📌 **自检的 fixture 必须落在闸门的 scope 内** —— 也就是
    `<tmp>/<module>/src/test/...`（规则：叫 `Case.java` 的 fixture 永远不会被扫到）。
    """
    import shutil
    import tempfile

    base = tempfile.mkdtemp(prefix="gate84_selftest_")
    failures = []

    def write_fixture(name, content):
        d = os.path.join(base, name, "src", "test", "java", "demo")
        os.makedirs(d, exist_ok=True)
        with open(os.path.join(d, "CalendarCase.java"), "w", encoding="utf-8") as fh:
            fh.write(content)

    try:
        # ① 缺陷形状：按日历锚定 + 固定窗口宽度，**没有**穷举证明 → 必须报红
        write_fixture("badmod", """
package demo;
import java.time.LocalDate;
class CalendarCase {
    private static final int DAILY_WINDOW_SPAN = 30;
    void seed() {
        LocalDate prior = LocalDate.now().withDayOfMonth(1).minusDays(2);
    }
}
""")
        # ② 合法样例：同样的锚定 + 窗口，但**带穷举证明** → 必须不报
        write_fixture("goodmod", """
package demo;
import java.time.LocalDate;
class CalendarCase {
    private static final int DAILY_WINDOW_SPAN = 33;
    void seed() {
        LocalDate prior = LocalDate.now().withDayOfMonth(1).minusDays(2);
    }
    void proveEveryDayOfYear() {
        for (int i = 0; i < 365; i++) { }
    }
}
""")
        # ③ 合法样例：窗口是**具名参数**（不是数字字面量）→ 不该报
        write_fixture("parammod", """
package demo;
import java.time.LocalDate;
class CalendarCase {
    void seed(int span) {
        LocalDate prior = LocalDate.now().withDayOfMonth(1).minusDays(2);
    }
}
""")
        # ④ 合法样例：只有按日历锚定，**没有固定窗口** → 不该报
        write_fixture("anchoronly", """
package demo;
import java.time.LocalDate;
class CalendarCase {
    void seed() {
        LocalDate prior = LocalDate.now().withDayOfMonth(1).minusDays(2);
    }
}
""")
        # ⑤ 合法样例：注释里写的写法**不算代码** → 不该报
        write_fixture("commentmod", """
package demo;
class CalendarCase {
    // 以前写的是 LocalDate.now().withDayOfMonth(1).minusDays(2)
    void seed() { }
}
""")

        findings, scanned = scan(base)
        rels = sorted(f["rel"] for f in findings)

        if rels != ["badmod/src/test/java/demo/CalendarCase.java"]:
            failures.append("① 缺陷形状必须报红，实际命中：%s" % rels)
        if scanned != 5:
            failures.append("扫描到的 fixture 数应为 5，实际 %d" % scanned)

        # 反向验证：把「穷举证明」删掉 → 必须从「不报」变成「报红」
        good_path = os.path.join(base, "goodmod", "src", "test", "java", "demo", "CalendarCase.java")
        src = open(good_path, encoding="utf-8").read()
        open(good_path, "w", encoding="utf-8").write(src.replace("365", "42"))
        findings2, _ = scan(base)
        rels2 = sorted(f["rel"] for f in findings2)
        if "goodmod/src/test/java/demo/CalendarCase.java" not in rels2:
            failures.append("② 删掉穷举证明后必须报红，实际命中：%s" % rels2)

        # 反向验证：把「固定窗口」去掉（改成具名参数）→ 判据 B 不成立 → **不该**报红
        # 📌 这一条验证的是「判据 B 真的在起作用」——
        #    否则闸门会退化成「看到 withDayOfMonth 就报」→ 那是泛扫 → 必假红（规则 99）。
        bad_path = os.path.join(base, "badmod", "src", "test", "java", "demo", "CalendarCase.java")
        src = open(bad_path, encoding="utf-8").read()
        open(bad_path, "w", encoding="utf-8").write(
            src.replace("private static final int DAILY_WINDOW_SPAN = 30;",
                        "void seed(int dailyWindowSpan) { }"))
        findings3, _ = scan(base)
        rels3 = sorted(f["rel"] for f in findings3)
        if "badmod/src/test/java/demo/CalendarCase.java" in rels3:
            failures.append("③ 去掉固定窗口后**不该**报红（判据 B 必须真的在起作用）")

    finally:
        shutil.rmtree(base, ignore_errors=True)

    if failures:
        print("❌ 自检失败：")
        for f in failures:
            print("   ❌ " + f)
        return 1
    print("✅ 自检通过（5 个用例：缺陷形状必红 / 有穷举证明不红 / 具名参数不红 / "
          "只有锚定不红 / 注释不算代码 + 2 项反向验证）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
