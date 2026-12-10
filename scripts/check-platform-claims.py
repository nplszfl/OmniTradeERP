#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 88 道闸门：**平台对接能力的对外宣称**必须与代码里的真实实现一致。

📌 **为什么需要这道闸门**（2026-12-09 实测踩出来的真缺陷）：

   `README.md` 的「支持平台」表原本长这样：

   ```
   | 平台 | 状态 | 平台 | 状态 |
   | 🛍️ Amazon | ✅ 已完成 | 🎵 TikTok Shop | ✅ 已完成 |
   | 🛒 eBay   | ✅ 已完成 | 🛍️ Temu      | 📦 预留     |
   | 🛍️ Shopee | ✅ 已完成 | 🌐 速卖通     | 📦 预留     |
   | 🛒 Lazada | ✅ 已完成 | 👗 SHEIN      | 📦 预留     |
   ```

   → **eBay / Lazada / TikTok 三行的「✅ 已完成」是假的。**

   实测代码（`erp-platform-service/src/main/java/.../impl/`）：

   | 适配器 | 文件 | 真实状态 |
   |---|---|---|
   | Amazon | `AmazonOrderSync.java` | ✅ 真实现（SP-API 签名 + OkHttp 真发请求） |
   | Shopee | `ShopeeOrderSync.java` | ✅ 真实现（Open API 签名 + OkHttp 真发请求） |
   | eBay   | `EbayOrderSync.java`   | 🔴 **未实现** → `throw notImplemented(...)` |
   | Lazada | `LazadaOrderSync.java` | 🔴 **未实现** → `throw notImplemented(...)` |
   | TikTok | `TiktokOrderSync.java` | 🔴 **未实现** → `throw notImplemented(...)` |

   这三个类里还留着当年的 `// TODO: 实现 XXX Trading API 对接` 注释。

📌 **为什么这个谎报特别贵**：

   - 访客点进 `EbayOrderSync` 一看就知道是空壳 → 「README 在吹牛」→ 整份文档不可信 → 掉头走。
   - 更糟的是**它「看起来」很专业**：表里 4 个平台都打了 ✅，比那种明写「未实现」的项目更像成品。
   - 而这项目的核心卖点恰恰是「跨境电商多平台」—— **这条谎报直接打在卖点上**。

📌 **为什么第 82 道闸门 `check-doc-claim-counts.py` 拦不住**：

   它查的是**数量**（微服务数 / 闸门数 / 测试数）。
   「eBay 接了没有」**不是一个数量**，是**一个布尔状态** → 它完全看不见。

📌 **两个能力轴要分开看**（这是本闸门最容易做错的地方）：

   | 轴 | 真相来源 | 覆盖平台 |
   |---|---|---|
   | **订单同步** | `erp-platform-service` 的 `*OrderSync.java` | Amazon / Shopee 真实现；eBay / Lazada / TikTok 未实现 |
   | **竞品价格抓取** | `erp-pricing-service` 的 `CompetitorScrapeServiceImpl` | Amazon / eBay / Shopee / Lazada 真实现（OkHttp + Jsoup） |

   → 文档里「订单同步」那一列和「竞品价格抓取」那一列**可以有不同的完成度**，
   闸门必须**按列判定**，不能把整行当成一个状态。

🚨 **2026-12-10 实测：这个闸门的第一版有个「假绿」，本版修掉了**

   第一版把**状态标记当成整行的属性**：

   ```python
   if has_not and plat not in ("Amazon", "Shopee"):
       continue   # ← 这一行让 eBay 的谎报被「预留」掩盖掉了
   ```

   → 在**原始的谎报 README** 上跑，第一版闸门输出 **「✅ 0 处问题」** —— **绿灯**。
   原因：那行是 `| 🛒 eBay | ✅ 已完成 | 🛍️ Temu | 📦 预留 |`，
   `预留` 是 **Temu 那一列**的状态，却被当成整行的状态 → eBay 被跳过。

   **教训**：**判据必须按「列 / 表格语义」归属，不能按「行」归属。**
   一行表格里有多个主体时，按行判 = 必然误判（这次是漏判，下次可能是误判）。

   本版的做法：
   ① 先把连续的 `|` 行**解析成表格**（表头 / 分隔行 / 数据行）；
   ② 由**表头**判定每一列的角色（哪个是「平台列」、哪个是「能力轴列」、哪个是「状态列」）
      —— **列的归属来自表头，不是来自行的位置猜测**；
   ③ 每个平台列的**状态列 = 到下一个平台列之间的那些列**；
   ④ 同一状态格里出现多个平台 → 按**分句**（`；` / `，`）拆开，各自归各自的状态。

   → 现在拿**原始的谎报 README** 跑，本闸门会报红（eBay / Lazada / TikTok 三处）。

📌 **判据不联网**（规则 99）：真相来源 = 本地源码 → 本地/CI 行为一致、不会 flaky。

📌 **扫描范围 = 保护范围**（规则 156）：

   - 扫 `*.md`（仓库根）+ `docs/*.md`（docs 一级）
   - **不扫 `docs/archive/`** —— 那是**历史快照**，文件顶部已写明「不代表当前状态」，
     里面的「✅ 5 大电商平台对接」是**当时的记录**，不是**现在的宣称**。
     （规则 99：宁可漏报不要误报 —— 把历史归档判成谎报 = 假红 = 闸门被忽略）

用法：
    python3 scripts/check-platform-claims.py             # 巡检（有问题 → exit 1）
    python3 scripts/check-platform-claims.py --verbose    # 打印每处判定细节
    python3 scripts/check-platform-claims.py --selftest   # 自检（反向验证判据本身）
"""

from __future__ import annotations

import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# ── 真相来源 1：订单同步适配器（erp-platform-service）──────────────────
PLATFORM_IMPL_DIR = os.path.join(
    REPO_ROOT, "erp-platform-service", "src", "main", "java")

# 📌 只认这 5 个**代码里真实存在适配器**的平台。
#    Temu / SHEIN / 速卖通 等在代码里**连适配器都没有** → 不硬凑（规则 99）。
PLATFORM_ALIASES = {
    "Amazon": "AmazonOrderSync",
    "Shopee": "ShopeeOrderSync",
    "eBay": "EbayOrderSync",
    "Lazada": "LazadaOrderSync",
    "TikTok": "TiktokOrderSync",
}

# 📌 订单同步的「关键方法」—— 只有这 4 个才代表「这个平台接通了没有」
SYNC_METHODS = ("syncOrders", "getOrderByNo", "syncOrderItems", "validateConfig")

# ── 真相来源 2：竞品价格抓取（erp-pricing-service）────────────────────
SCRAPE_IMPL_FILE = os.path.join(
    REPO_ROOT, "erp-pricing-service", "src", "main", "java", "com", "crossborder",
    "pricing", "service", "impl", "CompetitorScrapeServiceImpl.java")

# ── 扫描范围 ─────────────────────────────────────────────────────────
#    📌 与第 67 / 87 道闸门保持一致（规则 156：扫描范围 = 保护范围）
DOC_GLOBS = ["*.md", "docs/*.md"]

# ── 「宣称已实现」的标记 ─────────────────────────────────────────────
DONE_MARKERS = (
    "\u2705",             # ✅
    "\u5df2\u5b8c\u6210",  # 已完成
    "\u5df2\u5bf9\u63a5",  # 已对接
    "\u5df2\u5b9e\u73b0",  # 已实现
    "\u5df2\u652f\u6301",  # 已支持
    "\u5df2\u63a5\u5165",  # 已接入
    "Done", "Complete", "Supported",
)

# ── 「宣称未实现」的标记 ─────────────────────────────────────────────
NOT_DONE_MARKERS = (
    "\u672a\u5b9e\u73b0",        # 未实现
    "\u5c1a\u672a\u5b9e\u73b0",  # 尚未实现
    "\u6ca1\u5b9e\u73b0",        # 没实现
    "\u672a\u63a5\u5165",        # 未接入
    "\u9884\u7559",              # 预留
    "\u89c4\u5212\u4e2d",        # 规划中
    "\u6682\u4e0d\u652f\u6301",  # 暂不支持
    "Not implemented", "Planned",
    "\U0001f51c",                # 🔜
    "\u23f3",                    # ⏳
)

# 📌 代码里「未实现」的证据 ──────────────────────────────────────────
NOT_IMPL_CODE_MARKERS = (
    "notImplemented(",
    "\u672a\u5b9e\u73b0",  # 未实现
    "not implemented",
    "TODO",
)

# 📌 表头关键词 ───────────────────────────────────────────────────────
#    「这一列是平台列」—— 决定**状态归属于谁**
PLATFORM_HEADER_HINTS = (
    "\u5e73\u53f0",       # 平台
    "platform",
    "Marketplace",
    "marketplace",
)
#    「这一列是哪个能力轴」
AXIS_ORDER_HINTS = (
    "\u8ba2\u5355\u540c\u6b65",  # 订单同步
    "Order sync", "order sync", "Order Sync",
)
AXIS_SCRAPE_HINTS = (
    "\u7ade\u54c1",              # 竞品
    "Competitor", "competitor",
)

# 📌 平台别名 → 文档里可能出现的写法
_PLATFORM_RE = re.compile(
    "|".join(re.escape(p) for p in sorted(PLATFORM_ALIASES, key=len, reverse=True)),
    re.I)

# 📌 状态格内的分句符 —— 同一格里不同平台的状态不同，必须拆开
CLAUSE_SPLIT_RE = re.compile(r"[；;，,]")


def _read(path):
    try:
        with open(path, encoding="utf-8", errors="replace") as fh:
            return fh.read()
    except (IOError, OSError):
        return ""


def _iter_java_files(base):
    if not os.path.isdir(base):
        return
    for dirpath, dirnames, filenames in os.walk(base):
        dirnames[:] = [d for d in dirnames if d not in ("target", "node_modules", ".git")]
        for fn in sorted(filenames):
            if fn.endswith(".java"):
                yield os.path.join(dirpath, fn)


def _method_bodies(text):
    """抽出每个 public 方法的**方法体**（粗粒度：到下一个方法声明为止）。"""
    out = []
    for m in re.finditer(r"\bpublic\s+[\w<>, \[\]\.]+\s+(\w+)\s*\([^)]*\)\s*\{", text):
        name = m.group(1)
        start = m.end()
        nxt = re.search(r"\n\s*(?:@Override|public |private |protected )", text[start:])
        end = start + (nxt.start() if nxt else min(len(text) - start, 4000))
        out.append((name, text[start:end]))
    return out


def order_sync_status():
    """订单同步能力：{平台: (状态, 证据)}，状态 ∈ {"implemented", "not_implemented"}。"""
    classes = {}
    for path in _iter_java_files(PLATFORM_IMPL_DIR):
        text = _read(path)
        for plat, cls in PLATFORM_ALIASES.items():
            if not re.search(r"\bclass\s+" + cls + r"\b", text):
                continue
            bodies = _method_bodies(text)
            relevant = [(n, b) for n, b in bodies if n in SYNC_METHODS]
            if not relevant:
                continue
            not_impl = False
            evidence = ""
            for n, b in relevant:
                for marker in NOT_IMPL_CODE_MARKERS:
                    if marker in b:
                        not_impl = True
                        evidence = "%s() -> %s" % (n, marker)
                        break
                if not_impl:
                    break
            if not_impl:
                classes[plat] = ("not_implemented",
                                  "%s: %s" % (os.path.basename(path), evidence))
            else:
                has_http = ("OkHttpClient" in text or "HttpClient" in text
                            or "sendHttpRequest" in text or "Signer" in text)
                classes[plat] = ("implemented",
                                 "%s: %d 个同步方法均有真实实现%s"
                                 % (os.path.basename(path), len(relevant),
                                    "，含真实 HTTP 调用" if has_http else ""))
    return classes


def scrape_status():
    """竞品价格抓取能力：{平台: (状态, 证据)}。

    真相来源 = `CompetitorScrapeServiceImpl` 里**真实支持的平台分支**
    （`case "Amazon" -> ...` 等；不在分支里的平台会落到 `default -> throw`）。
    """
    text = _read(SCRAPE_IMPL_FILE)
    if not text:
        return {}
    cases = re.findall(r'case\s+"([^"]+)"\s*->', text)
    out = {}
    for plat in PLATFORM_ALIASES:
        if plat in cases:
            out[plat] = ("implemented",
                         "CompetitorScrapeServiceImpl: case \"%s\"" % plat)
        else:
            out[plat] = ("not_implemented",
                         "CompetitorScrapeServiceImpl: 无 \"%s\" 分支 → default 抛异常" % plat)
    return out


def user_visible_docs():
    """扫 `*.md` + `docs/*.md`（**不含** docs/archive/ —— 历史快照不是现在的宣称）。"""
    import glob
    out = []
    for pattern in DOC_GLOBS:
        base = os.path.join(REPO_ROOT, os.path.dirname(pattern))
        name = os.path.basename(pattern)
        for p in sorted(glob.glob(os.path.join(base, name))):
            rel = os.path.relpath(p, REPO_ROOT)
            if rel.startswith("docs" + os.sep + "archive"):
                continue
            out.append(rel)
    return out


# ── 表格解析 ─────────────────────────────────────────────────────────

def _split_row(line):
    """把一行 markdown 表格切成单元格（去掉首尾的 `|`）。"""
    s = line.strip()
    if s.startswith("|"):
        s = s[1:]
    if s.endswith("|"):
        s = s[:-1]
    return [c.strip() for c in s.split("|")]


def _is_separator_row(cells):
    return bool(cells) and all(
        re.fullmatch(r":?-{2,}:?", c.replace(" ", "")) for c in cells)


def _tables(lines):
    """把连续的 `|` 行切成表格：[(header_cells, [(cells, lineno), ...])]"""
    out = []
    i = 0
    while i < len(lines):
        if lines[i].strip().startswith("|"):
            j = i
            while j < len(lines) and lines[j].strip().startswith("|"):
                j += 1
            block = [(_split_row(l), j0 + 1) for j0, l in enumerate(lines[i:j], start=i)]
            while block and not any(block[-1][0]):
                block.pop()
            if len(block) >= 2 and _is_separator_row(block[1][0]):
                out.append((block[0][0], block[2:]))
            i = j
        else:
            i += 1
    return out


def _platforms_in(text):
    """文本里出现的平台名（保持出现顺序，去重）。"""
    found = []
    for m in _PLATFORM_RE.finditer(text):
        for plat in PLATFORM_ALIASES:
            if re.fullmatch(re.escape(plat), m.group(0), re.I):
                if plat not in found:
                    found.append(plat)
                break
    return found


def _axis_of(header_cell):
    """由表头判定该列是哪个能力轴：'order' / 'scrape' / None（未定）。"""
    if not header_cell:
        return None
    for hint in AXIS_ORDER_HINTS:
        if hint in header_cell:
            return "order"
    for hint in AXIS_SCRAPE_HINTS:
        if hint in header_cell:
            return "scrape"
    return None


def _is_platform_header(header_cell):
    if not header_cell:
        return False
    return any(hint in header_cell for hint in PLATFORM_HEADER_HINTS)


def _status_of(text):
    """返回 'done' / 'not_done' / None。**同时出现两者 → 以 not_done 为准**（更保守）。"""
    has_done = any(k in text for k in DONE_MARKERS)
    has_not = any(k in text for k in NOT_DONE_MARKERS)
    if has_not:
        return "not_done"
    if has_done:
        return "done"
    return None


def _claims_for_row(header, row):
    """从一行表格里抽出所有「平台 → 状态宣称」。

    返回 [(平台, 状态, 轴)]，轴 ∈ {'order', 'scrape', None}
    📌 **列的归属来自表头**（哪一列是平台列），不是来自行的位置猜测。
    """
    out = []
    n = len(row)

    # 平台列：优先看表头；表头认不出时，退化为「内容里含平台名的列」
    plat_cols = [i for i, h in enumerate(header) if _is_platform_header(h)]
    if not plat_cols:
        plat_cols = [i for i, c in enumerate(row) if _platforms_in(c)]
    if not plat_cols:
        return out

    for pos, c in enumerate(plat_cols):
        plats = _platforms_in(row[c])
        if not plats:
            continue
        next_c = plat_cols[pos + 1] if pos + 1 < len(plat_cols) else n

        # ① 状态写在平台自己这一格里
        own_status = _status_of(row[c])
        if own_status is not None:
            axis = _axis_of(header[c]) if c < len(header) else None
            for clause in CLAUSE_SPLIT_RE.split(row[c]):
                cp = _platforms_in(clause)
                cs = _status_of(clause)
                if cp and cs:
                    for p in cp:
                        out.append((p, cs, axis))
            continue

        # ② 状态在后面的列里 → 归属到「到下一个平台列之间」的那些列
        for cc in range(c + 1, next_c):
            if cc >= n:
                break
            text = row[cc]
            axis = _axis_of(header[cc]) if cc < len(header) else None
            st = _status_of(text)
            if st is None:
                continue
            inner = _platforms_in(text)
            if inner:
                # 状态格里也提到了平台 → 按分句精确归属
                for clause in CLAUSE_SPLIT_RE.split(text):
                    ip = _platforms_in(clause)
                    ist = _status_of(clause)
                    if ip and ist:
                        for p in ip:
                            out.append((p, ist, axis))
            else:
                for p in plats:
                    out.append((p, st, axis))
    return out


def analyze(doc_text, order_truth, scrape_truth, rel="<memory>"):
    """在一段文档文本里找出「宣称已完成但代码未实现」的平台。

    返回 [(行号, 平台, 轴, 证据, 文件)]
    """
    findings = []
    lines = doc_text.split("\n")
    for header, rows in _tables(lines):
        for row_cells, lineno in rows:
            if not any(row_cells):
                continue
            for plat, st, axis in _claims_for_row(header, row_cells):
                if st != "done":
                    continue
                # 轴未定 → 默认按「订单同步」判（README「支持平台」表的原始语义）
                key = "scrape" if axis == "scrape" else "order"
                truth = scrape_truth if key == "scrape" else order_truth
                real = truth.get(plat, ("unknown", "找不到实现"))[0]
                if real == "implemented":
                    continue
                findings.append((lineno, plat, key,
                                 truth.get(plat, ("unknown", ""))[1], rel))
    return findings


def main() -> int:
    verbose = "--verbose" in sys.argv
    selftest = "--selftest" in sys.argv

    order = order_sync_status()
    scrape = scrape_status()

    if verbose:
        print("=== 代码实测：订单同步 ===")
        for plat in sorted(PLATFORM_ALIASES):
            st, ev = order.get(plat, ("unknown", "找不到适配器实现类"))
            print("  %-8s %-16s %s" % (plat, st, ev))
        print("=== 代码实测：竞品价格抓取 ===")
        for plat in sorted(PLATFORM_ALIASES):
            st, ev = scrape.get(plat, ("unknown", "找不到抓取实现"))
            print("  %-8s %-16s %s" % (plat, st, ev))
        print()

    if selftest:
        return _selftest(order, scrape)

    findings = []
    for rel in user_visible_docs():
        findings.extend(analyze(_read(os.path.join(REPO_ROOT, rel)),
                                order, scrape, rel))

    if findings:
        print("\u274c 平台对接宣称闸门：发现 %d 处问题\n" % len(findings))
        for lineno, plat, axis, evidence, rel in findings:
            axis_cn = "竞品价格抓取" if axis == "scrape" else "订单同步"
            print("  [A] `%s:%d` 把平台 **%s** 的**%s**标成「\u2705 已完成」，"
                  "但代码里**未实现**（%s）\n"
                  "      → 对外宣称与真实实现相反\n" % (rel, lineno, plat, axis_cn, evidence))
        print(
            "\n📌 规则 51：**手写结论会静默过期** —— 脚本只算事实，"
            "不检查「我关于这些事实的结论还对不对」。\n"
            "   README 写「eBay 已完成」→ 开发者点进 EbayOrderSync 一看是 `throw notImplemented`\n"
            "   → 「README 在吹牛」→ 整份文档不可信 → 掉头走（漏斗流失）。\n"
            "✅ 修法：把未实现的平台标成「\u23f3 未实现（调用会抛错）」，"
            "或真的把它实现了。")
        return 1

    print("\u2705 平台对接宣称：所有「\u2705 已完成」均与代码真实实现一致"
          "（订单同步 %d 平台 / 竞品抓取 %d 平台 已核对）"
          % (len(order), len(scrape)))
    return 0


def _selftest(order, scrape):
    """自检（规则 40 / 75）：判据本身必须能抓住原缺陷形状，且不能误报。

    📌 **反向验证必须落在真实文档形态上** —— 用合成文本验证「表格多列归属」这个
    曾经出错的地方（第一版按行归属 → 对 eBay 的谎报假绿）。
    """
    failures = []

    # ① 原始的谎报表格（两个平台成对）→ 必须抓到 eBay / TikTok / Lazada
    lying = (
        "| \u5e73\u53f0 | \u72b6\u6001 | \u5e73\u53f0 | \u72b6\u6001 |\n"
        "|------|------|------|------|\n"
        "| \U0001f6d5 Amazon | \u2705 \u5df2\u5b8c\u6210 | \U0001f3b5 TikTok Shop | \u2705 \u5df2\u5b8c\u6210 |\n"
        "| \U0001f6d2 eBay | \u2705 \u5df2\u5b8c\u6210 | \U0001f6d5 Temu | \U0001f4e6 \u9884\u7559 |\n"
        "| \U0001f6d5 Shopee | \u2705 \u5df2\u5b8c\u6210 | \U0001f310 \u901f\u5356\u901a | \U0001f4e6 \u9884\u7559 |\n"
        "| \U0001f6d2 Lazada | \u2705 \u5df2\u5b8c\u6210 | \U0001f457 SHEIN | \U0001f4e6 \u9884\u7559 |\n"
    )
    got = analyze(lying, order, scrape, "<selftest-lying>")
    got_platforms = sorted({p for _, p, _, _, _ in got})
    if got_platforms != ["Lazada", "TikTok", "eBay"]:
        failures.append("① 谎报表格：期望抓到 eBay/Lazada/TikTok，实际抓到 %s"
                        % (got_platforms or "（无）—— 假绿！"))

    # ② 诚实的双轴表格 → 必须 0 命中
    honest = (
        "| \u5e73\u53f0 | \u8ba2\u5355\u540c\u6b65 | \u7ade\u54c1\u4ef7\u683c\u6293\u53d6 |\n"
        "|------|------|------|\n"
        "| \U0001f6d5 Amazon | \u2705 \u5df2\u5b8c\u6210 | \u2705 \u5df2\u5b8c\u6210 |\n"
        "| \U0001f6d5 Shopee | \u2705 \u5df2\u5b8c\u6210 | \u2705 \u5df2\u5b8c\u6210 |\n"
        "| \U0001f6d2 eBay | \u23f3 **\u672a\u5b9e\u73b0**\uff08\u8c03\u7528\u4f1a\u629b\u9519\uff09 | \u2705 \u5df2\u5b8c\u6210 |\n"
        "| \U0001f6d2 Lazada | \u23f3 **\u672a\u5b9e\u73b0**\uff08\u8c03\u7528\u4f1a\u629b\u9519\uff09 | \u2705 \u5df2\u5b8c\u6210 |\n"
        "| \U0001f3b5 TikTok Shop | \u23f3 **\u672a\u5b9e\u73b0**\uff08\u8c03\u7528\u4f1a\u629b\u9519\uff09 | \u2014 |\n"
    )
    got = analyze(honest, order, scrape, "<selftest-honest>")
    if got:
        failures.append("② 诚实双轴表格：期望 0 命中，实际 %s（假红）"
                        % sorted({p for _, p, _, _, _ in got}))

    # ③ 同一状态格里多个平台 → 按分句归属，只抓真正「已完成」的那个
    mixed = (
        "| \u5e73\u53f0 | \u72b6\u6001 |\n"
        "|------|------|\n"
        "| Amazon\u3001eBay | Amazon \u2705 \u5df2\u5b8c\u6210\uff1beBay \u2705 \u5df2\u5b8c\u6210 |\n"
    )
    got = analyze(mixed, order, scrape, "<selftest-mixed>")
    got_platforms = sorted({p for _, p, _, _, _ in got})
    if got_platforms != ["eBay"]:
        failures.append("③ 同格多平台：期望只抓 eBay，实际 %s" % (got_platforms or "（无）"))

    # ④ 真实仓库文档 → 必须 0 命中（否则说明 README 自己有谎报）
    for rel in user_visible_docs():
        got = analyze(_read(os.path.join(REPO_ROOT, rel)), order, scrape, rel)
        if got:
            failures.append("④ 真实文档 `%s`：期望 0 命中，实际 %s"
                            % (rel, sorted({p for _, p, _, _, _ in got})))

    # ⑤ 回归：Temu 的「预留」不得掩盖 eBay（第一版的假绿）
    ebay_hits = [f for f in analyze(lying, order, scrape, "<selftest-5>") if f[1] == "eBay"]
    if not ebay_hits:
        failures.append("⑤ 回归：Temu 的「预留」掩盖了 eBay 的谎报（第一版的假绿）")

    if failures:
        print("\u274c 平台对接宣称闸门自检：%d 项失败\n" % len(failures))
        for f in failures:
            print("  - " + f)
        return 1

    print("\u2705 平台对接宣称闸门自检：5/5 通过")
    print("   ① 谎报表格抓到 eBay/Lazada/TikTok（按列归属，不是按行）")
    print("   ② 诚实双轴表格 0 误报")
    print("   ③ 同一状态格内多平台按分句归属")
    print("   ④ 真实仓库文档 0 命中")
    print("   ⑤ 回归：第一版「预留掩盖 eBay」的假绿已修掉")
    return 0


if __name__ == "__main__":
    sys.exit(main())
