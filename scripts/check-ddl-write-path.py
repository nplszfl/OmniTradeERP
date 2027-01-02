#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""第 85 道闸门：**「有 DDL 无写路径」的表** —— 建了表，却没有任何代码往里写。

📌 **为什么需要这道闸门**（2026-12-03 实测踩出来的真缺陷）：

   `erp_inventory_prediction_db.inventory_turnover` 这张表**从建库起就存在**：

   ```sql
   CREATE TABLE IF NOT EXISTS inventory_turnover (
       id BIGINT AUTO_INCREMENT PRIMARY KEY,
       product_id BIGINT NOT NULL,
       calculation_period_days INT NOT NULL,
       turnover_rate DECIMAL(10,4) NOT NULL,
       avg_inventory DECIMAL(10,2),
       total_sales_quantity BIGINT,
       total_sales_amount DECIMAL(10,2),
       inventory_days INT,
       start_date DATE NOT NULL,
       end_date DATE NOT NULL,
       create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
       INDEX idx_product_id (product_id),
       INDEX idx_start_end_dates (start_date, end_date)
   );
   ```

   字段齐全、索引都设计好了 —— **但整个模块没有实体、没有 Repository、没有写路径**
   → **表永远是空的**。

   而 `GET /api/v1/inventory-prediction/turnover` 接口**看上去完全正常**：
   它实时算一个周转率返回给前端，页面也照样渲染数字。
   **但那个数字只活在一次 HTTP 响应里** —— 没有历史、没有趋势、没有对比。

   → 「功能看起来在，数据其实从没产生过」（规则 126 的同款病灶）。

📌 **为什么已有的闸门都没抓到**（规则 102：闸门覆盖的盲区不按规则编号来）：

   | 闸门 | 它查什么 | 为什么漏了 |
   |---|---|---|
   | `check-sql-schema.py` | 代码里的 SQL ↔ DDL 的**表/列对得上吗** | 它查「**代码引用的**表在不在 DDL 里」；这张表**没人引用** → 没进候选集 |
   | `check-seed-table-refs.py` | 种子引用的表建过没有 | **没种子**就没人引用 → 查不到 |
   | `check-db-schema-provision.py` | 库能不能被建出来 | 库能建、表能建 → **它只管「建得出来」** |
   | `check-in-memory-storage.py` | 内存 list 冒充持久化 | 这里**连内存 list 都没有** —— 是什么都没有 |

   → **四个闸门查的都是「已有的东西对不对」**，**没有一个查「该有的东西有没有」**。

📌 **本闸门的判据**（刻意收窄，避免误伤 —— 规则 99）：

   对每个 `database/<module>-service.sql` 里 `CREATE TABLE` 出来的表，
   在**对应模块的 `src/main`** 里找**写路径**。写路径认这三种：

   | 形态 | 怎么认 | 对应写法 |
   |---|---|---|
   | **A · JPA 实体** | `@Table(name = "x")` / `@Table("x")` | `SalesPrediction` 这类 |
   | **B · 裸 SQL 写** | `INSERT INTO x` / `REPLACE INTO x` / `UPDATE x` | `JdbcTemplate` 里的字符串 |
   | **C · MyBatis-Plus** | `BaseMapper` + `@TableName("x")` | `erp-common` 那套 |

   三种都认不到 → **报红**。

📌 **豁免（每条都有反向探针，规则 202）**：

   1. **表名在模块 `src/main` 里被提到过**（任意形式：SQL 片段、常量、注释里出现）
      → 说明作者**知道这张表**。但**光提到不算写路径** → 只豁免「完全没提到」的情况。
      ⚠️ 这一条让判据**偏松**：一张只被 SELECT 的表也会被豁免。
      → 代价是**可能漏报**，收益是**绝不误报**（规则 99：宁可漏报不要误报）。
   2. **模块目录不存在**（`database/xxx-service.sql` 没有对应的 `erp-xxx-service/`）
      → 跳过（说明这个 DDL 文件是给别的模块用的，或模块已改名）。

📌 **为什么不做成「必须有 INSERT」**：
   有的表是**只读表**（外部系统写入、本服务只查），比如同步过来的
   `competitor_product`（竞品价格是定价服务抓来的）。
   → 强制要求「本模块写」会**逼人写无用的写路径** → 那比空表更糟。

📌 **反向验证**（规则 40 / 75）：
   ① 在某个模块里新增一张 `CREATE TABLE` 且代码里不碰 → 必须报红；
   ② 给它加一行 `@Table(name = "x")` → 必须转绿；
   ③ 还原 → 必须绿，且 `diff -q` 确认工作树干净。

用法：
    python3 scripts/check-ddl-write-path.py           # 巡检（有问题 → exit 1）
    python3 scripts/check-ddl-write-path.py --verbose  # 打印明细
    python3 scripts/check-ddl-write-path.py --self-test  # 自检（注入缺陷必须变红）
"""

from __future__ import annotations

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DB_DIR = os.path.join(ROOT, "database")

# ── DDL 里的建表语句 ─────────────────────────────────────────────────────
# ⚠️ **必须先剥注释** —— 否则 `-- CREATE TABLE IF NOT EXISTS xxx` 这种
#    注释掉的示例会被当成真表（→ 报红 → 假红）。
CREATE_TABLE_RE = re.compile(
    r"CREATE\s+TABLE\s+(?:IF\s+NOT\s+EXISTS\s+)?`?([A-Za-z_][A-Za-z0-9_]*)`?",
    re.IGNORECASE,
)

# ── 写路径 A · JPA 实体 ──────────────────────────────────────────────────
# 📌 认**两种写法**：`@Table(name = "x")`（本仓库主流）和 `@Table("x")`。
#    只认一种 = 双向失明（规则 100）。
JPA_TABLE_RE = re.compile(
    r"@Table(?:Name)?\s*\(\s*(?:name\s*=\s*)?\"([A-Za-z_][A-Za-z0-9_]*)\""
)

# ── 写路径 B · 裸 SQL 写 ─────────────────────────────────────────────────
# 📌 必须**拼起相邻字符串字面量**再看 —— 真实写法是跨行的：
#     jdbcTemplate.update("INSERT INTO inventory_turnover "
#         + "(product_id, ...) VALUES (?, ...)", ...);
#    不拼接就一个都检测不到。
RAW_WRITE_RE = re.compile(
    r"\b(INSERT\s+INTO|REPLACE\s+INTO|UPDATE)\s+(?:[`A-Za-z_][\w]*\s*\.\s*)?`?([A-Za-z_][A-Za-z0-9_]*)`?",
    re.IGNORECASE,
)

# ── 写路径 C · MyBatis-Plus ──────────────────────────────────────────────
# 📌 `@TableName("x")` 已在 JPA_TABLE_RE 里覆盖（正则里 `@Table(?:Name)?`）。
#    MyBatis-Plus 的 `BaseMapper<T>` **不带表名** → 靠实体上的 `@TableName` 判定。

# 系统库 / 工具表 → 不算业务表
IGNORED_TABLES = {
    "if", "not", "exists",
}

# 📌 **「故意如此」的表** —— 显式白名单 + 逐条写清理由（规则 12 / 99）
#
#   判据无法从「有没有写路径」推断出「**这张表是不是故意不写的**」。
#   只能**显式白名单 + 逐条写清理由** —— 与 `check-silent-failures.py`
#   的 `BENIGN_CATCH_OWNERS` 同一套做法。
#
#   ⚠️ 白名单**必须逐条写清理由** → 理由消失的那一刻，这条豁免就该被质疑。
#      （`docs/.disabled-endpoints` 就是这个道理：黑名单是「我们没有这个东西」的断言。）
KNOWN_INTENTIONAL = {
    ("erp-ai-assistant-service", "chat_session"): (
        "会话**故意**存在 Redis 里（ChatSessionStore，Redis + TTL 2 小时 + 跨副本共享），"
        "不落 MySQL —— 见 AIAssistantServiceImpl 的注释与 ChatSessionStore 的 javadoc。"
        "这张表是 DDL 里的历史遗留；真要落库需要另一套「会话持久化」需求。"
    ),
    ("erp-ai-assistant-service", "chat_message"): (
        "同上：消息**故意**存在 Redis 列表里（ChatSessionStore.append / load），"
        "不落 MySQL —— 与 chat_session 是同一个架构决定。"
    ),
}

# ══════════════════════════════════════════════════════════════════════
# 🔴 **2027-01-02 补：`database/init.sql` 也在判据范围内**
#
#    改之前本闸门**只扫 `*-service.sql`**（`if not sql_name.endswith("-service.sql"): continue`），
#    而 `database/init.sql` 里建了 **23 张表**、**被全部 6 个 compose 文件挂载执行**
#    （`docker-compose.yml` / `full` / `lite` / `minimal` / `prod` / `test` / `audit`）
#    → 这些表**在真实库里存在**，却**完全在闸门视野之外**。
#
#    实测（2027-01-02）：`init.sql` 的 23 张表里有 **7 张**既无实体也无写路径，
#    其中 6 张是化石表、1 张（`t_platform_product_mapping`）是真缺口。
#    而闸门当时的输出是「完全没人提到的表：**0** 张」—— **它什么都没查，却报全绿**。
#
#    📌 **这就是 skill 里反复强调的「假绿比没有闸门更糟」**：
#    报「0 张」和「真的有 0 张」在输出上长得一模一样，
#    但前者是「我没看」，后者是「我看了，没有」。
#
# ══════════════════════════════════════════════════════════════════════

# 📌 `init.sql` 按**库名**归属模块（`USE \`erp_order\`;` 之后的表属于该模块）。
#    这与 `*-service.sql` 按**文件名**归属不同，所以要单独一张映射表。
INIT_SQL_DB_TO_MODULE = {
    "erp_order": "erp-order-service",
    "erp_product": "erp-product-service",
    "erp_inventory": "erp-inventory-service",
    "erp_warehouse": "erp-warehouse-service",
    "erp_user": "erp-user-service",
    "erp_finance": "erp-finance-service",
    "erp_platform": "erp-platform-service",
}

# 📌 **化石表** —— `init.sql` 里的历史遗留，已被各模块 `*-service.sql` 的表**取代**。
#    ⚠️ **刻意不接线**：给它们补实体会造出**第二套数据模型** ——
#    两套库存表/仓库表并存时，写哪一套、读哪一套都没有权威答案，
#    数据会静默分叉（`t_inventory` 有 100 件、`erp_inventory` 有 80 件，
#    而没有任何代码会告诉你该信哪个）。
#
#    ⚠️ **但也不许悄悄消失**：它们仍然在真实库里建着，
#    所以必须在白名单里**逐条写清「被谁取代」** ——
#    理由消失（模块表被删/改名）的那一刻，这条豁免就该被质疑。
KNOWN_FOSSIL_IN_INIT = {
    ("erp-inventory-service", "t_inventory"): (
        "被 `inventory-service.sql` 的 `erp_inventory` 取代（活库存表，"
        "见 InventoryServiceImpl）。化石表在库里仍会建出来，但无代码读写。"
    ),
    ("erp-inventory-service", "t_inventory_log"): (
        "被 `inventory-service.sql` 的 `erp_inventory_log` 取代（库存变动流水）。"
    ),
    ("erp-warehouse-service", "t_warehouse"): (
        "被 `warehouse-service.sql` 的 `wms_warehouse` 取代（见 WarehouseServiceImpl）。"
    ),
    ("erp-warehouse-service", "t_warehouse_in_out"): (
        "被 `wms_inbound_order` / `wms_outbound_order` 取代 —— "
        "出入库单是「库存动作的凭证」，比这张笼统的 in/out 表多了类型、状态、明细。"
    ),
    ("erp-warehouse-service", "t_warehouse_in_out_item"): (
        "被 `wms_inbound_detail` / `wms_outbound_detail` 取代（同上）。"
    ),
    ("erp-finance-service", "t_finance_flow"): (
        "被 `finance-service.sql` 的 `fin_record` 取代 —— "
        "`fin_record` 多了账户余额快照（before/after）、分类、状态机，"
        "能支撑 `reconcile()` 的余额连续性校验，这张表做不到。"
    ),
    ("erp-product-service", "t_platform_product_mapping"): (
        "被 `t_product_platform_sku`（实体 `ProductPlatformSku`）取代 —— "
        "两者都是「内部 SKU ↔ 平台 SKU」的映射，字段几乎一一对应："
        "`internal_sku`↔`sku_id`、`platform`↔`platform`、`shop_id`↔`shop_id`、"
        "`platform_sku`↔`platform_sku`、`platform_product_id`↔`platform_product_id`。"
        "\n"
        "⚠️ **而且它的 `internal_sku` 与库里真实字段对不上**：`t_product_sku` 的"
        "唯一标识是 `sku_code`（VARCHAR + UNIQUE），而这张表用 `internal_sku` —— "
        "接线就要先决定「internal_sku 到底指 sku_code 还是 sku_id」，"
        "而 `t_product_sku` 里**没有** `internal_sku` 这一列（只有 `id` 和 `sku_code`）。"
        "\n"
        "⚠️ **它多一个 UNIQUE(internal_sku, platform, shop_id)，而 `t_product_platform_sku` 没有** —— "
        "也就是说接线后会变成「同一个内部 SKU 在同一平台同一店铺有两条映射」，"
        "订单同步按哪一条查平台 SKU 就成了不确定的。"
        "\n"
        "→ 正确做法是**给 `t_product_platform_sku` 补 UNIQUE**，而不是复活这张表。"
    ),
}


def strip_sql_comments(sql: str) -> str:
    """去掉 -- 行注释、# 行注释、/* */ 块注释。"""
    sql = re.sub(r"/\*.*?\*/", " ", sql, flags=re.DOTALL)
    sql = re.sub(r"--[^\n]*", " ", sql)
    sql = re.sub(r"(?m)^\s*#[^\n]*$", " ", sql)
    return sql


def java_sources(module_dir: str):
    """模块 src/main 下所有 .java 的文本（拼成一个大 blob）。"""
    src = os.path.join(module_dir, "src", "main")
    if not os.path.isdir(src):
        return ""
    parts = []
    for dirpath, dirnames, filenames in os.walk(src):
        dirnames[:] = [d for d in dirnames if d not in {"target", "node_modules", ".git"}]
        for name in filenames:
            if not name.endswith(".java"):
                continue
            path = os.path.join(dirpath, name)
            try:
                with open(path, encoding="utf-8") as fh:
                    parts.append(fh.read())
            except (OSError, UnicodeDecodeError):
                continue
    return "\n".join(parts)


def module_dir_for(sql_filename: str):
    """`inventory-prediction-service.sql` → `erp-inventory-prediction-service/`。"""
    stem = os.path.splitext(sql_filename)[0]
    candidates = [stem, "erp-" + stem]
    for c in candidates:
        path = os.path.join(ROOT, c)
        if os.path.isdir(path):
            return path
    return None


def collect_orphans():
    """返回 [{sql_file, table, module, reason}] —— 有 DDL 但找不到写路径的表。

    📌 **白名单里的表不返回**，但会单独收集到 {@link intentional} 里报出来
    （让豁免**可见**，而不是静默消失 —— 规则 33：真相来源要能自动跟上）。
    """
    orphans = []
    intentional = []
    if not os.path.isdir(DB_DIR):
        return orphans, intentional

    for sql_name in sorted(os.listdir(DB_DIR)):
        if not sql_name.endswith("-service.sql"):
            continue
        sql_path = os.path.join(DB_DIR, sql_name)
        try:
            with open(sql_path, encoding="utf-8") as fh:
                raw = fh.read()
        except (OSError, UnicodeDecodeError):
            continue

        module = module_dir_for(sql_name)
        if module is None:
            # 📌 豁免 2：没有对应模块目录 → 跳过（不是本模块的表）
            continue
        module_name = os.path.basename(module)

        blob = java_sources(module)
        if not blob:
            continue
        blob_lower = blob.lower()
        # 📌 拼起相邻字符串字面量（写路径 B 的前提）
        blob_joined = re.sub(r'"\s*\+\s*"', "", blob)

        tables = []
        seen = set()
        for m in CREATE_TABLE_RE.finditer(strip_sql_comments(raw)):
            table = m.group(1).lower()
            if table in IGNORED_TABLES or table in seen:
                continue
            seen.add(table)
            tables.append(table)

        for table in tables:
            # 📌 **显式白名单**：故意不写的表 → 不报红，但**要报出来**（可见）
            if (module_name, table) in KNOWN_INTENTIONAL:
                intentional.append({
                    "sql_file": sql_name,
                    "table": table,
                    "module": module_name,
                    "reason": KNOWN_INTENTIONAL[(module_name, table)],
                })
                continue
            # 📌 豁免 1：模块代码里**提到过**这张表 → 不报（宁可漏报不要误报）
            if table not in blob_lower:
                orphans.append({
                    "sql_file": sql_name,
                    "table": table,
                    "module": module_name,
                })

    # ══════════════════════════════════════════════════════════════
    # 📌 **2027-01-02 补：`database/init.sql` 的表也扫**
    #
    #    它按**库名**归属模块（`USE \`erp_order\`;` 之后的表属于该模块），
    #    与 `*-service.sql` 按文件名归属不同。
    # ══════════════════════════════════════════════════════════════
    init_path = os.path.join(DB_DIR, "init.sql")
    if os.path.exists(init_path):
        try:
            with open(init_path, encoding="utf-8") as fh:
                init_raw = strip_sql_comments(fh.read())
        except (OSError, UnicodeDecodeError):
            init_raw = ""

        # 按 USE `<db>`; 切分，追踪每张表属于哪个库
        cur_db = None
        for line in init_raw.split("\n"):
            m_use = re.search(r"USE\s+`?(\w+)`?\s*;", line, re.I)
            if m_use:
                cur_db = m_use.group(1).lower()
                continue
            m_ct = CREATE_TABLE_RE.search(line)
            if not m_ct:
                continue
            table = m_ct.group(1).lower()
            if table in IGNORED_TABLES:
                continue
            module_name = INIT_SQL_DB_TO_MODULE.get(cur_db or "")
            if module_name is None:
                # 库名不在映射表里 → 无法归属，跳过（并保持静默，避免误报）
                continue
            module = os.path.join(ROOT, module_name)
            if not os.path.isdir(module):
                continue
            blob = java_sources(module)
            if not blob:
                continue

            # 📌 化石表白名单（逐条写了「被谁取代」）
            if (module_name, table) in KNOWN_FOSSIL_IN_INIT:
                intentional.append({
                    "sql_file": "init.sql",
                    "table": table,
                    "module": module_name,
                    "reason": KNOWN_FOSSIL_IN_INIT[(module_name, table)],
                })
                continue

            if table not in blob.lower():
                orphans.append({
                    "sql_file": "init.sql",
                    "table": table,
                    "module": module_name,
                })

    return orphans, intentional


def check_mentions_only():
    """更严格的一档：表被提到过，但**没有任何写路径**。

    📌 这一档默认**只报告、不失败**（`--strict` 才 exit 1）——
       因为「只读表」是合法设计（外部系统写、本服务只查）。
    """
    orphans = []
    if not os.path.isdir(DB_DIR):
        return orphans

    for sql_name in sorted(os.listdir(DB_DIR)):
        if not sql_name.endswith("-service.sql"):
            continue
        sql_path = os.path.join(DB_DIR, sql_name)
        try:
            with open(sql_path, encoding="utf-8") as fh:
                raw = fh.read()
        except (OSError, UnicodeDecodeError):
            continue

        module = module_dir_for(sql_name)
        if module is None:
            continue
        module_name = os.path.basename(module)
        blob = java_sources(module)
        if not blob:
            continue
        blob_joined = re.sub(r'"\s*\+\s*"', "", blob)

        entity_tables = {t.lower() for t in JPA_TABLE_RE.findall(blob)}
        raw_write_tables = {m.group(2).lower() for m in RAW_WRITE_RE.finditer(blob_joined)}

        tables = []
        seen = set()
        for m in CREATE_TABLE_RE.finditer(strip_sql_comments(raw)):
            table = m.group(1).lower()
            if table in IGNORED_TABLES or table in seen:
                continue
            seen.add(table)
            tables.append(table)

        for table in tables:
            if table in entity_tables or table in raw_write_tables:
                continue
            if (module_name, table) in KNOWN_INTENTIONAL:
                continue
            orphans.append({
                "sql_file": sql_name,
                "table": table,
                "module": module_name,
            })
    return orphans


def self_test() -> int:
    """自检：注入一张「有 DDL 无写路径」的表 → 必须报红；补上写路径 → 必须转绿。"""
    print("=" * 78)
    print("第 85 道闸门 自检")
    print("=" * 78)

    before, before_intentional = collect_orphans()
    print(f"① 当前真实仓库：有 DDL 无写路径的表 = {len(before)} 张")
    for item in before:
        print(f"     - {item['sql_file']} :: {item['table']}（模块 {item['module']}）")
    print(f"   显式白名单（故意不写）= {len(before_intentional)} 张")
    for item in before_intentional:
        print(f"     - {item['sql_file']} :: {item['table']}（模块 {item['module']}）")

    # ── 注入缺陷：在某个真实模块的 DDL 里加一张没人写的表 ─────────────────
    sql_name = "inventory-prediction-service.sql"
    sql_path = os.path.join(DB_DIR, sql_name)
    module = module_dir_for(sql_name)
    if module is None:
        print("❌ 自检失败：找不到 inventory-prediction-service 对应的模块目录")
        return 1

    with open(sql_path, encoding="utf-8") as fh:
        original = fh.read()

    injection = (
        "\n-- 🔍 自检注入：一张有 DDL、但代码里完全不碰的表\n"
        "CREATE TABLE IF NOT EXISTS zz_gate_selftest_probe (\n"
        "    id BIGINT AUTO_INCREMENT PRIMARY KEY,\n"
        "    payload VARCHAR(50)\n"
        ");\n"
    )
    try:
        with open(sql_path, "w", encoding="utf-8") as fh:
            fh.write(original + injection)

        injected, _ = collect_orphans()
        hit = any(item["table"] == "zz_gate_selftest_probe" for item in injected)
        if not hit:
            print("❌ 自检失败：注入的表**没有**被报出来 → 闸门对这张表失明了")
            return 1
        print("② 注入缺陷后 → ✅ 报红（发现 zz_gate_selftest_probe）")

        # ── 补上写路径（用 JPA 实体的写法）→ 必须转绿 ──────────────────
        entity_dir = os.path.join(module, "src", "main", "java", "com", "crossborder",
                                  "inventoryprediction", "entity")
        os.makedirs(entity_dir, exist_ok=True)
        entity_path = os.path.join(entity_dir, "ZzGateSelfTestProbe.java")
        entity_src = (
            "package com.crossborder.inventoryprediction.entity;\n\n"
            "import jakarta.persistence.Table;\n\n"
            "/** 闸门自检临时夹具（自检结束后删除）。 */\n"
            "@Table(name = \"zz_gate_selftest_probe\")\n"
            "public class ZzGateSelfTestProbe {\n"
            "}\n"
        )
        with open(entity_path, "w", encoding="utf-8") as fh:
            fh.write(entity_src)

        fixed, _ = collect_orphans()
        still = any(item["table"] == "zz_gate_selftest_probe" for item in fixed)
        if still:
            print("❌ 自检失败：补上 @Table 写路径后**仍然**报红 → 豁免规则失效")
            return 1
        print("③ 补上写路径（@Table）后 → ✅ 转绿")

        # ── 还原 ───────────────────────────────────────────────────────
        os.remove(entity_path)
        with open(sql_path, "w", encoding="utf-8") as fh:
            fh.write(original)
        restored, _ = collect_orphans()
        if any(item["table"] == "zz_gate_selftest_probe" for item in restored):
            print("❌ 自检失败：还原后仍然报红")
            return 1
        print("④ 还原后 → ✅ 仍然报红的是真实的缺陷表（数量与 ① 一致）")
        print(f"     还原后有 DDL 无写路径的表 = {len(restored)} 张")
        if len(restored) != len(before):
            print("❌ 自检失败：还原后的数量与注入前不一致 → 还原不干净")
            return 1

    finally:
        # 📌 无论成败都要还原，绝不把自检残留留在工作树里
        with open(sql_path, "w", encoding="utf-8") as fh:
            fh.write(original)
        if os.path.exists(entity_path):
            os.remove(entity_path)

    print("=" * 78)
    print("✅ 自检通过")
    return 0


def main() -> int:
    verbose = "--verbose" in sys.argv
    strict = "--strict" in sys.argv

    if "--self-test" in sys.argv:
        return self_test()

    orphans, intentional = collect_orphans()
    mentions_only = check_mentions_only()

    print("=" * 78)
    print("「有 DDL 无写路径」巡检（第 85 道闸门）")
    print("=" * 78)
    print(f"完全没人提到的表：{len(orphans)} 张")
    print(f"提到过但找不到写路径的表：{len(mentions_only)} 张（可能是只读表 → 仅提示）")
    print(f"显式白名单（故意不写）：{len(intentional)} 张\n")

    if orphans:
        print("🔴 以下表**建了 DDL，却没有任何代码往里写** → 表永远是空的：\n")
        for item in orphans:
            print(f"   ❌ {item['sql_file']} :: `{item['table']}`（模块 {item['module']}）")
        print()
        print("📌 修法：补实体 + Repository + 写路径（或明确写下「这张表是只读的、由 X 写入」）")
        print("📌 参考本仓库已修过的同款：")
        print("     · sales_prediction / replenishment_suggestion / prediction_task")
        print("       → 见 PredictionPersistenceServiceImpl（2026-11-19）")
        print("     · seo_optimization / product_highlights / ab_test_result")
        print("       → 见 product-description 模块（74c2607）")
        print("     · inventory_turnover → 见 InventoryTurnoverServiceImpl（2026-12-03）")
        print()

    if intentional and (verbose or True):
        # 📌 **豁免也要可见** —— 否则白名单就变成了「垃圾桶」
        print("📋 显式白名单（**故意**没有写路径，理由写在脚本里）：\n")
        for item in intentional:
            print(f"   · {item['sql_file']} :: `{item['table']}`（模块 {item['module']}）")
            print(f"     理由：{item['reason']}")
        print()

    if mentions_only and verbose:
        print("🟡 提到过、但没找到写路径的表（**仅提示**，可能是只读表）：\n")
        for item in mentions_only:
            print(f"   · {item['sql_file']} :: `{item['table']}`（模块 {item['module']}）")
        print()

    if orphans:
        return 1
    if strict and mentions_only:
        return 1
    if not orphans and not mentions_only:
        print("✅ 每一张有 DDL 的表都能在代码里找到写路径")
    return 0


if __name__ == "__main__":
    sys.exit(main())
