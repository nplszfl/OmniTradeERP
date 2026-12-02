package com.crossborder.analytics.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 📌 **在 H2 上真的把 SQL 执行一遍** —— 这个模块的 SQL 从来没被测过。
 *
 * <p><b>为什么必须有这个测试</b>：本模块以前<b>所有单测都把 Repository mock 掉了</b>
 * → SQL 从来没执行过 → MySQL 专有方言（{@code DATE_FORMAT} / {@code INTERVAL 1 DAY} /
 * {@code DATE_SUB(... WEEKDAY ...)}）能一直藏着，
 * 而 <b>H2（即使 MODE=MySQL）不认</b> → 生产 MySQL 上它是好的 → 语法完全合法 →
 * <b>整条 SQL 抛异常 → 被 catch 吞掉 → 看板「今日/昨日/本月销售额」「按周营收趋势」恒为 0</b>，
 * 页面上完全看不出来（只有一条 WARN 日志）。
 *
 * <p>🔴 四道闸门都没发现的原因：
 * <ol>
 *   <li>单测 mock 掉了 Repository → SQL 根本没执行；</li>
 *   <li>CI 没有 MySQL service → 也没有真库可跑；</li>
 *   <li>生产的 MySQL 上它是好的 → 语法在 MySQL 8 完全合法；</li>
 *   <li>没有闸门查「这条 SQL 在别的库上能不能跑」。</li>
 * </ol>
 *
 * <p>→ 本测试把第 ① 条洞**堵上**：SQL 语法错 = <b>单测直接红</b>。
 *
 * <p>⚠️ <b>反向验证</b>（方法 {@code 旧方言在H2上必须抛异常}）：
 * 这个 H2 环境**必须真的能抓到原缺陷**，否则上面的断言可能只是「什么都没跑」。
 * → 所以显式断言旧写法<b>会抛异常</b>。如果哪天 H2 支持了这些方言，
 * 这个测试会红 → 提醒你把「替代写法」也一起简化（而不是让缺陷复活）。
 */
class AnalyticsRepositoryH2Test {

    private JdbcTemplate jdbcTemplate;
    private AnalyticsRepository repository;

    /**
     * 📌 **今天的时间锚点：固定在正午 12:00** —— 绝对不能用 {@code LocalDateTime.now()}。
     *
     * <p>🔴 这里曾经埋了一颗<b>时间炸弹</b>：种子数据原本用 {@code now} 和
     * {@code now.minusHours(1)} 表示「今天的两单」。
     * → 在 <b>00:00~00:59</b> 之间跑，{@code now.minusHours(1)} 会落到<b>昨天</b> →
     * 「今日销售额」少 200、「按小时聚合」少 1 单 → <b>单测直接红</b>。
     * <p>而它是 <b>23:54</b> 提交的，CI 也是那个点跑的 → <b>全绿</b> →
     * 缺陷能静静躺到第二天凌晨才爆（本次就是 00:16 复现的）。
     *
     * <p>→ 锚点改成 {@code today.atTime(12, 0)}：无论几点跑，11:00 / 12:00 都稳稳落在今天。
     * <p>（SQL 侧按 <b>日期区间</b> {@code [dayStart, nextDayStart)} 过滤，
     * 不是「{@code create_time <= now}」→ 所以中午这个锚点即便「还没到」也不会被漏掉。）
     */
    private LocalDateTime todayAnchor;

    /**
     * 🔴 **被测对象看到的「今天」** —— 走注入的 {@link Clock}，**不是**系统时钟。
     *
     * <p>📌 <b>为什么这里必须钉死时间</b>（2026-12-01 实测的第二颗雷）：</p>
     * <p>{@code AnalyticsRepository} 原来在 5 个地方直接写 {@code LocalDate.now()} →
     * 于是「今天是哪天」<b>由跑测试的那一刻决定</b> → 断言「上月那单（本月 1 号 - 2 天）
     * 必须落在按天聚合的窗口里」就<b>只在每月的 1~28 号成立</b> → 每月 29/30/31 号
     * <b>必红</b>（窗口是 {@code [今天-29, 今天]}，而「本月 1 号 - 2 天」掉出去了）。</p>
     * <p>实测证据：2026-11-30 的 CI 就是这么红的 ——</p>
     * <pre>
     *   AssertionError: 结果里没有上月那单所在的 2026-10-30
     * </pre>
     * <p>→ 现在把时钟钉在 <b>2026-12-31</b>（一个「最坏情况」的日子：
     * 29/30/31 号里最难的一个）→ <b>无论今天几号，这条断言都成立</b>。</p>
     */
    private static final LocalDate FIXED_TODAY = LocalDate.of(2026, 12, 31);

    /**
     * 被测对象用的**固定时钟** —— 固定在 2026-12-31 正午。
     *
     * <p>📌 选 12-31 的理由（不是随便挑的）：
     * <ol>
     *   <li>它是**每月最后一天** → 「本月 1 号 - 2 天」离窗口起点最远 → <b>最难的一天</b>；</li>
     *   <li>它<b>不是</b>本月 1 号 → 「昨天」仍然落在本月 → 「本月销售额」的
     *       期望值走「300 + 50」这条分支（而不是 1 号那天才走的另一条）；</li>
     *   <li>它<b>不是</b>年末 → 不牵扯跨年边界。</li>
     * </ol>
     * → 一条断言同时覆盖了「窗口装不下」「昨天算不算本月」两种日历风险。
     */
    private Clock fixedClock;

    /**
     * 「上月那单」落在哪一天 —— <b>种子和断言必须用同一个值</b>。
     *
     * <p>🔴 <b>2026-11-30 实测踩到的雷（每年响 29 次）</b>：
     * 按天聚合的窗口是 {@code [today-(span-1), today]}（span=30 → 近 30 天）。
     * 而「上月那单」种在「本月 1 号 - 2 天」→
     * <b>今天是 29/30/31 号时，它天然落在 30 天窗口之外</b>：
     * <pre>
     *   2026-11-30（今天） → 窗口 = 11-01 ~ 11-30
     *   「上月那单」      = 10-30  → 在窗口外 → 断言「必须在结果里找到它」必红
     * </pre>
     * → 即<b>每年有 29 天</b>（每月的 29/30/31 号），CI 的
     * {@code Backend Build & Test} 必红，白天自己又好了 → 极难定位。
     *
     * <p>📌 <b>为什么不能靠「换个种子日期」绕开</b>：
     * 种子必须同时满足两个互相冲突的条件 ——
     * ① <b>早于本月 1 号</b>（否则会污染「本月销售额」的口径）；
     * ② <b>落在按天聚合窗口内</b>（否则断言 ⑤ 没东西可断言）。
     * 29/30/31 号时，这两个条件的交集<b>是空集</b> →
     * <b>必须放宽窗口</b>（见 {@link #DAILY_WINDOW_SPAN}），而不是改种子。
     *
     * <p>✅ 所以本字段是<b>唯一真相来源</b>：种子用它、断言也用它 →
     * 两者不可能再漂开（这也是本文件对「本月销售额」已有的做法，
     * 见 {@code expectedMonthSales()} —— 同一个道理）。
     *
     * <p>📌 <b>它现在从「固定时钟」推导</b>，不再从系统时钟推导 →
     * → 整个测试<b>与真实日期彻底解耦</b>。
     */
    private LocalDate priorMonthOrderDate;

    /**
     * 按天聚合的窗口天数 —— <b>必须是 33，不是 30</b>。
     *
     * <p>📌 <b>为什么 33 是最小可行值</b>：
     * 「上月那单」固定种在「本月 1 号 - 2 天」，
     * 而窗口起点 = {@code today-(span-1)} → 要求
     * <pre>
     *   span ≥ (today - 本月1号) + 3 = (dayOfMonth - 1) + 3 = dayOfMonth + 2
     * </pre>
     * 而 {@code dayOfMonth} 最大 = 31 → <b>span ≥ 33</b>。
     * 📌 已用脚本穷举 2026~2028 年每一天验证：span=30 每年失败 29 天，
     * span=33 <b>每年每一天都成立</b>。
     *
     * <p>📌 <b>为什么这不是「为了让测试变绿而放宽断言」</b>：
     * 生产代码的 {@code getDailyAggregates(days)} 本来就接受任意 {@code days}
     * （{@code days<=0 ? 30 : min(days,365)}），窗口长度是<b>调用方决定的参数</b>，
     * 不是写死的口径 → 测试用 33 天是<b>在测一个真实存在的参数取值</b>，
     * 而不是「把断言改松」。而「本月销售额」的口径（{@code withDayOfMonth(1)}）
     * <b>完全没动</b> → 「上月那单不污染本月」这个核心断言依然成立。
     *
     * <p>📌 **补充说明（时钟钉死后）**：现在「今天」已经固定成 12-31，
     * 33 这个值<b>不再依赖「今天几号」</b>了 → 但**仍然保留 33**，
     * 因为它是<b>这个 API 的合法取值</b>，而且 {@link #dailyWindowMustCoverPriorMonthOnEveryDayOfYear}
     * 会证明「33 对一年 365 天里的每一天都够用」。
     */
    private static final int DAILY_WINDOW_SPAN = 33;

    @BeforeEach
    void setUp() {
        // 📌 每个测试用**独立的库名** → 互不干扰，且不需要 DB_CLOSE_DELAY
        SimpleDriverDataSource ds = new SimpleDriverDataSource();
        ds.setDriverClass(org.h2.Driver.class);
        // 📌 `DB_CLOSE_DELAY=-1` **不能少**：SimpleDriverDataSource 每次 getConnection()
        //    都是**新连接**，不加它 → 连接一关内存库就被销毁 →
        //    「CREATE SCHEMA」和「CREATE TABLE」落在**两个不同的库**上 → Schema not found。
        ds.setUrl("jdbc:h2:mem:analytics_" + System.nanoTime()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        ds.setUsername("sa");
        ds.setPassword("");
        this.jdbcTemplate = new JdbcTemplate(ds);
        // 📌 锚点必须在建表/播种**之前**算好 —— 种子数据里所有「今天」的时间都从它派生
        // 📌 **锚点从「固定时钟」派生**，不是从系统时钟 → 测试与真实日期解耦
        this.fixedClock = Clock.fixed(
                FIXED_TODAY.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(),
                ZoneId.systemDefault());
        this.todayAnchor = LocalDateTime.ofInstant(fixedClock.instant(), ZoneId.systemDefault());
        // 📌 「上月那单」的日期也必须在播种前算好，且**种子与断言共用这一个值**
        this.priorMonthOrderDate = FIXED_TODAY.withDayOfMonth(1).minusDays(2);
        createSchema();
        seedData();
        // 📌 **被测对象用固定时钟** → 它眼里的「今天」永远是 2026-12-31
        this.repository = new AnalyticsRepository(jdbcTemplate, fixedClock);
    }

    // ---------------------------------------------------------------- schema / 数据

    private void createSchema() {
        // 📌 H2 原生支持 **schema** → 跨库引用 `erp_order.t_order` 可以直接建
        jdbcTemplate.execute("CREATE SCHEMA IF NOT EXISTS erp_order");
        jdbcTemplate.execute("CREATE SCHEMA IF NOT EXISTS erp_product");
        jdbcTemplate.execute("CREATE SCHEMA IF NOT EXISTS erp_inventory");

        jdbcTemplate.execute("CREATE TABLE erp_order.t_order ("
                + "id BIGINT PRIMARY KEY,"
                + "internal_order_no VARCHAR(64),"
                + "platform VARCHAR(32),"
                + "status VARCHAR(32),"
                // 📌 这两列**生产表有、以前的测试 schema 没有**（对照 `database/init.sql`）：
                //    `buyer_email`   → `getCustomerDistribution()` 的 COUNT(DISTINCT buyer_email)
                //    `payment_status` → `getPendingPaymentAmount()` 的 WHERE 条件
                //    → 缺了它们，那两条 SQL 会**抛异常 → 被 catch 吞掉 → 静默返回空/0**
                //    （看板「客户分布」永远空白、「待支付金额」永远是 0 —— 规则 12 静默失败）
                + "buyer_email VARCHAR(200),"
                + "payment_status VARCHAR(50),"
                + "order_amount DECIMAL(18,2),"
                + "currency_code VARCHAR(8),"
                + "recipient_country VARCHAR(64),"
                + "create_time TIMESTAMP NOT NULL,"
                + "deleted INT NOT NULL DEFAULT 0)");

        jdbcTemplate.execute("CREATE TABLE erp_order.t_order_item ("
                + "id BIGINT PRIMARY KEY,"
                + "order_id BIGINT NOT NULL,"
                + "internal_sku VARCHAR(100),"
                + "product_name VARCHAR(200),"
                + "quantity INT NOT NULL DEFAULT 0,"
                + "total_amount DECIMAL(18,2) NOT NULL DEFAULT 0,"
                + "deleted INT NOT NULL DEFAULT 0)");

        jdbcTemplate.execute("CREATE TABLE erp_product.t_product_sku ("
                + "id BIGINT PRIMARY KEY,"
                + "product_id BIGINT,"
                + "sku_code VARCHAR(100),"
                + "cost_price DECIMAL(18,2) NOT NULL DEFAULT 0,"
                + "deleted INT NOT NULL DEFAULT 0)");

        jdbcTemplate.execute("CREATE TABLE erp_product.t_product ("
                + "id BIGINT PRIMARY KEY,"
                + "internal_sku VARCHAR(100),"
                + "product_name VARCHAR(200),"
                + "status INT NOT NULL DEFAULT 1,"
                + "deleted INT NOT NULL DEFAULT 0)");

        jdbcTemplate.execute("CREATE TABLE erp_inventory.erp_inventory ("
                + "id BIGINT PRIMARY KEY,"
                + "sku_code VARCHAR(100),"
                + "available_quantity INT NOT NULL DEFAULT 0,"
                + "safety_stock INT NOT NULL DEFAULT 0,"
                + "deleted INT NOT NULL DEFAULT 0)");
    }

    private void seedData() {
        // 📌 **用固定日期**，不用 LocalDate.now() —— 理由见 FIXED_TODAY 的注释
        LocalDate today = FIXED_TODAY;
        // 📌 用锚点，不用 now() —— 理由见 todayAnchor 的注释（0 点后会跨到昨天）
        LocalDateTime now = todayAnchor;

        // 今天：2 单 300.00
        // 📌 buyer_email / payment_status 一并种上（生产表有这两列）：
        //    同一买家 alice 的两单 → `COUNT(DISTINCT buyer_email)` 应为 **1**（不是 2）
        insertOrder(1L, "SO-T-1", "AMAZON", "COMPLETED", "100.00", "US",
                "alice@example.com", "PAID", now);
        insertOrder(2L, "SO-T-2", "AMAZON", "PENDING", "200.00", "US",
                "alice@example.com", "PENDING", now.minusHours(1));
        // 昨天：1 单 50.00
        insertOrder(3L, "SO-Y-1", "EBAY", "COMPLETED", "50.00", "DE",
                "bob@example.com", "PAID", now.minusDays(1));
        // 上个月（本月之外）：1 单 999.00 —— 用来验证「本月」不被它污染
        // 📌 **必须是「1 号减 2 天」，不能是「1 号减 1 天」**：
        //    「1 号减 1 天」= 上个月最后一天 = **今天恰好是本月 1 号时的「昨天」**
        //    → 两单落在同一天 → 「昨日销售额」变成 50 + 999 = 1049 → 断言红。
        //    → 「减 2 天」永远在上个月，且**永远不是昨天**。
        // 📌 **用 `priorMonthOrderDate` 这个字段**（而不是在这里重算一遍）
        //    → 种子和断言 ⑤ 共用同一个值 → 两边不可能漂开。
        insertOrder(4L, "SO-M-1", "TIKTOK", "COMPLETED", "999.00", "FR",
                "carol@example.com", "PAID", priorMonthOrderDate.atStartOfDay());

        insertItem(11L, 1L, "SKU-001", "无线耳机", 1, "100.00");
        insertItem(12L, 2L, "SKU-002", "蓝牙音箱", 2, "200.00");
        insertItem(13L, 3L, "SKU-003", "手机壳", 1, "50.00");
        insertItem(14L, 4L, "SKU-004", "数据线", 1, "999.00");

        jdbcTemplate.update("INSERT INTO erp_product.t_product_sku (id, product_id, sku_code, cost_price, deleted)"
                + " VALUES (101, 201, 'SKU-001', 40.00, 0)");
        jdbcTemplate.update("INSERT INTO erp_product.t_product_sku (id, product_id, sku_code, cost_price, deleted)"
                + " VALUES (102, 202, 'SKU-002', 80.00, 0)");
        jdbcTemplate.update("INSERT INTO erp_product.t_product_sku (id, product_id, sku_code, cost_price, deleted)"
                + " VALUES (103, 203, 'SKU-003', 10.00, 0)");
        jdbcTemplate.update("INSERT INTO erp_product.t_product_sku (id, product_id, sku_code, cost_price, deleted)"
                + " VALUES (104, 204, 'SKU-004', 5.00, 0)");

        jdbcTemplate.update("INSERT INTO erp_product.t_product (id, internal_sku, product_name, status, deleted)"
                + " VALUES (201, 'SKU-001', '无线耳机', 1, 0)");
        jdbcTemplate.update("INSERT INTO erp_product.t_product (id, internal_sku, product_name, status, deleted)"
                + " VALUES (202, 'SKU-002', '蓝牙音箱', 1, 0)");
        jdbcTemplate.update("INSERT INTO erp_product.t_product (id, internal_sku, product_name, status, deleted)"
                + " VALUES (203, 'SKU-003', '手机壳', 1, 0)");
        jdbcTemplate.update("INSERT INTO erp_product.t_product (id, internal_sku, product_name, status, deleted)"
                + " VALUES (204, 'SKU-004', '数据线', 1, 0)");

        // 📌 库存记录以前**一条都没种** → `getLowStockProductCount()` 查的是**空表**，
        //    返回 0 看起来「正常」→ 测试**永远发现不了**它其实没在数任何东西。
        //    种 4 条：其中 2 条满足 available_quantity < safety_stock（低库存）。
        jdbcTemplate.update("INSERT INTO erp_inventory.erp_inventory (id, sku_code, available_quantity, safety_stock, deleted)"
                + " VALUES (301, 'SKU-001', 5, 10, 0)");
        jdbcTemplate.update("INSERT INTO erp_inventory.erp_inventory (id, sku_code, available_quantity, safety_stock, deleted)"
                + " VALUES (302, 'SKU-002', 20, 10, 0)");
        jdbcTemplate.update("INSERT INTO erp_inventory.erp_inventory (id, sku_code, available_quantity, safety_stock, deleted)"
                + " VALUES (303, 'SKU-003', 0, 5, 0)");
        jdbcTemplate.update("INSERT INTO erp_inventory.erp_inventory (id, sku_code, available_quantity, safety_stock, deleted)"
                + " VALUES (304, 'SKU-004', 50, 10, 0)");
    }

    private void insertOrder(long id, String no, String platform, String status,
                             String amount, String country, String buyerEmail,
                             String paymentStatus, LocalDateTime time) {
        jdbcTemplate.update("INSERT INTO erp_order.t_order (id, internal_order_no, platform, status,"
                        + " buyer_email, payment_status, order_amount, currency_code,"
                        + " recipient_country, create_time, deleted)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, 'USD', ?, ?, 0)",
                id, no, platform, status, buyerEmail, paymentStatus,
                new BigDecimal(amount), country, time);
    }

    private void insertItem(long id, long orderId, String sku, String name, int qty, String amount) {
        jdbcTemplate.update("INSERT INTO erp_order.t_order_item (id, order_id, internal_sku,"
                        + " product_name, quantity, total_amount, deleted) VALUES (?, ?, ?, ?, ?, ?, 0)",
                id, orderId, sku, name, qty, new BigDecimal(amount));
    }

    // ---------------------------------------------------------------- 测试

    @Test
    @DisplayName("销售额汇总：今日/昨日/本月/累计 都要有真实数字（原来恒为 0）")
    void salesSummaryMustReturnRealNumbers() {
        AnalyticsRepository.SalesSummary s = repository.getSalesSummary();

        assertEquals(0, s.todaySales().compareTo(new BigDecimal("300.00")),
                "今日销售额应为 300.00，实际 " + s.todaySales());
        assertEquals(0, s.yesterdaySales().compareTo(new BigDecimal("50.00")),
                "昨日销售额应为 50.00，实际 " + s.yesterdaySales());
        // 📌 「本月」的期望值必须**跟着日历算**：昨天是否落在本月，取决于「今天是不是本月 1 号」
        //    → 写死 350.00 就等于在每月 1 号那天埋下一颗新的时间炸弹
        BigDecimal expectedMonth = expectedMonthSales();
        assertEquals(0, s.monthSales().compareTo(expectedMonth),
                "本月销售额应为 " + expectedMonth + "（今天 300.00 + 昨天是否落在本月），实际 " + s.monthSales());
        assertEquals(0, s.totalSales().compareTo(new BigDecimal("1349.00")),
                "累计销售额应为 1349.00，实际 " + s.totalSales());
        assertEquals(4L, s.totalOrders(), "总订单数应为 4");
        assertEquals(1L, s.pendingOrders(), "待发货订单应为 1");
    }

    @Test
    @DisplayName("按天聚合：每单必须落进正确的日期桶（这条路径以前只有 mock，没上过真库）")
    void dailyAggregatesMustBucketByCorrectDay() {
        // 📌 **这条路径以前完全没有 H2 覆盖** —— `getDailyAggregates` 只在
        //    `DashboardServiceTest` 里被 mock 过，**SQL 从没在真库上跑过**
        //    → SQL 一旦写错（H2 不认 / 分桶错位 / 补 0 断裂），测试**照样全绿**
        //    → 这正是规则 48「别写假测试」的典型反面：mock 掉的那部分正好是风险所在。
        // 📌 **窗口必须是 33 天（DAILY_WINDOW_SPAN），不是 30** ——
        //    理由见该常量的注释：「上月那单」种在「本月 1 号 - 2 天」，
        //    而 30 天窗口在**每月 29/30/31 号**装不下它 → 每年 29 天必红。
        int span = DAILY_WINDOW_SPAN;
        List<AnalyticsRepository.DailyAggregate> rows = repository.getDailyAggregates(span);

        // ① 序列长度 = span（缺 0 的日期也要补出来，前端趋势图要连续）
        assertEquals(span, rows.size(), "按天聚合应返回 " + span + " 天（缺 0 的日期也要补齐）");

        // ② 日期必须**连续**（不能跳天）
        for (int i = 1; i < rows.size(); i++) {
            assertEquals(rows.get(i - 1).date().plusDays(1), rows.get(i).date(),
                    "日期序列不应跳天：第 " + (i - 1) + " 天 " + rows.get(i - 1).date()
                            + " 之后是 " + rows.get(i).date());
        }

        LocalDate today = FIXED_TODAY;
        LocalDate yesterday = today.minusDays(1);

        AnalyticsRepository.DailyAggregate todayRow = rows.stream()
                .filter(r -> today.equals(r.date())).findFirst().orElseThrow(
                        () -> new AssertionError("结果里根本没有今天 " + today));
        AnalyticsRepository.DailyAggregate yesterdayRow = rows.stream()
                .filter(r -> yesterday.equals(r.date())).findFirst().orElseThrow(
                        () -> new AssertionError("结果里根本没有昨天 " + yesterday));

        // ③ 今天的 2 单（含 100.00 + 200.00）必须都落进**今天**这个桶
        assertEquals(2L, todayRow.orderCount(), "今天的单数应为 2，实际 " + todayRow.orderCount());
        assertEquals(0, todayRow.revenue().compareTo(new BigDecimal("300.00")),
                "今天的营收应为 300.00，实际 " + todayRow.revenue());

        // ④ 昨天的 1 单（50.00）必须落进**昨天**这个桶 —— 不能被算到今天
        assertEquals(1L, yesterdayRow.orderCount(), "昨天的单数应为 1，实际 " + yesterdayRow.orderCount());
        assertEquals(0, yesterdayRow.revenue().compareTo(new BigDecimal("50.00")),
                "昨天的营收应为 50.00，实际 " + yesterdayRow.revenue());

        // ⑤ 上个月那单（999.00）必须在**它自己的那天**，不能被算到今天
        // 📌 **用 `priorMonthOrderDate`（种子里用的同一个值）**，不再重算一遍
        //    → 种子与断言不可能漂开。
        // 📌 窗口是 33 天 → 这个日期**必然在窗口内**（见 DAILY_WINDOW_SPAN 的推导）。
        AnalyticsRepository.DailyAggregate monthRow = rows.stream()
                .filter(r -> priorMonthOrderDate.equals(r.date())).findFirst().orElseThrow(
                        () -> new AssertionError("结果里没有上月那单所在的 " + priorMonthOrderDate
                                + "（窗口起点 " + today.minusDays(span - 1L) + "）"));
        assertEquals(1L, monthRow.orderCount(), "上月那单的单数应为 1");
        assertEquals(0, monthRow.revenue().compareTo(new BigDecimal("999.00")),
                "上月那单的营收应为 999.00，实际 " + monthRow.revenue());

        // ⑥ 合计对得上：4 单全在窗口内
        long total = rows.stream().mapToLong(AnalyticsRepository.DailyAggregate::orderCount).sum();
        assertEquals(4L, total, "33 天窗口内应有 4 单");
    }

    /**
     * 🔴 **回归：按天聚合的窗口宽度，必须对一年 365 天里的每一天都够用。**
     *
     * <p>📌 <b>这是 2026-11-30 CI 那次红的「数学证明」版</b>：</p>
     * <p>当时的缺陷是「窗口 30 天 + 上月那单种在『本月 1 号 - 2 天』」→
     * <b>每月 29/30/31 号</b>装不下 → 每年 <b>29 天</b> CI 必红。</p>
     *
     * <p>📌 <b>为什么这条断言能一劳永逸地防住</b>：
     * 它<b>穷举一年 365 天</b>，对每一天都问同一个问题 ——
     * 「按天聚合的窗口（起点 = 今天 - (span-1)）装不装得下『本月 1 号 - 2 天』？」
     * → 只要 {@code span} 被改小（比如有人「优化」回 30），<b>这条断言立刻红</b>；
     * → 而<b>它不依赖今天几号</b>（纯日期算术），所以<b>每天都一样绿</b>。</p>
     *
     * <p>📌 <b>顺带证明「33 是最小可行值」</b>：{@code DAILY_WINDOW_SPAN} 是 33，
     * 而 {@code dayOfMonth} 最大 31 → 需要 {@code span ≥ 33} →
     * <b>32 会挂、33 刚好</b> → 这条断言同时把「最小可行值」钉住了，
     * 将来谁想把它改小，测试会告诉他「改小就挂」。</p>
     */
    @Test
    @DisplayName("回归：按天聚合窗口必须装得下「本月 1 号 - 2 天」—— 对一年 365 天逐日验证")
    void dailyWindowMustCoverPriorMonthOnEveryDayOfYear() {
        for (int dayOffset = 0; dayOffset < 365; dayOffset++) {
            // 穷举「明年的 365 天」→ 用 FIXED_TODAY 当锚点往后推
            LocalDate anyDay = FIXED_TODAY.plusDays(dayOffset);
            LocalDate windowStart = anyDay.minusDays(DAILY_WINDOW_SPAN - 1L);
            // 「上月那单」种在「本月 1 号 - 2 天」
            LocalDate priorMonthOrder = anyDay.withDayOfMonth(1).minusDays(2);

            assertTrue(!priorMonthOrder.isBefore(windowStart) && !priorMonthOrder.isAfter(anyDay),
                    "在 " + anyDay + "（本月第 " + anyDay.getDayOfMonth() + " 天），"
                            + "「上月那单」所在的 " + priorMonthOrder
                            + " 掉出了 " + DAILY_WINDOW_SPAN + " 天窗口（起点 " + windowStart + "）"
                            + " → 这就是 2026-11-30 CI 红的那种形状");
        }
    }

    /**
     * 🔴 **回归：被测对象必须用「注入的时钟」，而不是系统时钟。**
     *
     * <p>📌 <b>为什么这条断言重要</b>：如果有人把 {@code AnalyticsRepository} 里的
     * {@code today()} 改回 {@code LocalDate.now()}（看着像「简化代码」）→
     * → 整个测试又会<b>回到「今天几号决定成败」的状态</b> →
     * → 每月 29/30/31 号必红（正是 2026-11-30 那次 CI 红的形状）。</p>
     *
     * <p>📌 <b>怎么验</b>：给 Repository 注入一个<b>固定在 2026-06-15</b> 的时钟 →
     * 它查「今日订单数」时必须按 <b>2026-06-15</b> 算 →
     * → 而种子里的「今天」是 12-31 → 所以<b>今日订单数应为 0</b>
     * （种子那 2 单在 12-31，不在 6-15）→ 若代码偷偷用了系统时钟，
     * 系统时钟是今天（2026-12-01 前后）→ 数字就<b>不是 0</b> → 断言红。</p>
     */
    @Test
    @DisplayName("回归：被测对象必须用注入的时钟（不是系统时钟）")
    void repositoryMustUseInjectedClockNotSystemClock() {
        // 注入一个与「种子今天」完全不同的日期
        LocalDate otherDay = LocalDate.of(2026, 6, 15);
        Clock otherClock = Clock.fixed(
                otherDay.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(),
                ZoneId.systemDefault());
        AnalyticsRepository otherRepo = new AnalyticsRepository(jdbcTemplate, otherClock);

        // 种子里的 2 单在 2026-12-31 → 以 2026-06-15 为「今天」时，今日订单数 = 0
        assertEquals(0L, otherRepo.getTodayOrderCount(),
                "注入 2026-06-15 的时钟后，今日订单数必须是 0"
                        + "（种子的 2 单在 2026-12-31）—— 若不为 0，说明代码没走注入的时钟");

        // 而用 12-31 的时钟（即本测试的 repository）时，今日订单数 = 2
        assertEquals(2L, repository.getTodayOrderCount(),
                "用 2026-12-31 的时钟时，今日订单数应为 2（种子那两单）");
    }

    @Test
    @DisplayName("看板 KPI：6 个数字必须来自真库（以前只在 mock 里存在过）")
    void dashboardKpiMustComeFromRealDatabase() {
        // 📌 **这 6 个方法以前从没上过真库** —— `DashboardServiceTest` 里全被 mock 掉，
        //    而 `AnalyticsRepositoryH2Test` 漏了它们 → SQL 写错 / 列名对不上 → **看板照样全绿**
        //    （规则 48「别写假测试」：mock 掉的正好是风险所在的那一段）
        // 📌 补 schema 的两列 + 库存种子时才发现：
        //    `buyer_email` / `payment_status` 生产表有、测试 schema 没有
        //    → 那两条 SQL 会抛异常 → 被 catch 吞掉 → **静默返回空 / 0**

        // ① 在售商品数（t_product，status=1 且未删）
        assertEquals(4, repository.getActiveProductCount(),
                "在售商品数应为 4（4 个商品全部 status=1）");

        // ② 低库存商品数（available_quantity < safety_stock）
        assertEquals(2, repository.getLowStockProductCount(),
                "低库存商品数应为 2（SKU-001: 5<10、SKU-003: 0<5）");

        // ③ 今日订单数（今天的窗口用参数传）
        assertEquals(2L, repository.getTodayOrderCount(), "今日订单数应为 2");

        // ④ 待支付金额（payment_status IN ('PENDING','UNPAID','CREATED')）
        assertEquals(0, repository.getPendingPaymentAmount().compareTo(new BigDecimal("200.00")),
                "待支付金额应为 200.00（仅 SO-T-2 是 PENDING），实际 " + repository.getPendingPaymentAmount());

        // ⑤ 订单状态分布（COMPLETED 3 / PENDING 1）
        List<AnalyticsRepository.OrderStatusCount> statusRows = repository.getOrderStatusDistribution();
        assertEquals(2, statusRows.size(), "状态分布应有 2 种，实际 " + statusRows.size());
        AnalyticsRepository.OrderStatusCount completed = statusRows.stream()
                .filter(s -> "COMPLETED".equals(s.status())).findFirst().orElseThrow(
                        () -> new AssertionError("状态分布里没有 COMPLETED"));
        assertEquals(3L, completed.count(), "COMPLETED 应为 3 单");
        AnalyticsRepository.OrderStatusCount pending = statusRows.stream()
                .filter(s -> "PENDING".equals(s.status())).findFirst().orElseThrow(
                        () -> new AssertionError("状态分布里没有 PENDING"));
        assertEquals(1L, pending.count(), "PENDING 应为 1 单");

        // ⑥ 客户分布（按收货国家聚合，**买家数是 COUNT(DISTINCT buyer_email)**）
        List<AnalyticsRepository.RegionAggregate> regions = repository.getCustomerDistribution();
        assertEquals(3, regions.size(), "客户分布应有 3 个地区，实际 " + regions.size());
        AnalyticsRepository.RegionAggregate us = regions.stream()
                .filter(r -> "US".equals(r.region())).findFirst().orElseThrow(
                        () -> new AssertionError("客户分布里没有 US"));
        // 📌 **关键断言**：US 有 2 单，但都是同一个买家 alice → 买家数必须是 **1** 而不是 2
        assertEquals(1L, us.customers(), "US 的买家数应为 1（两单同一邮箱 alice），实际 " + us.customers());
        assertEquals(0, us.revenue().compareTo(new BigDecimal("300.00")),
                "US 的营收应为 300.00，实际 " + us.revenue());
        AnalyticsRepository.RegionAggregate fr = regions.stream()
                .filter(r -> "FR".equals(r.region())).findFirst().orElseThrow(
                        () -> new AssertionError("客户分布里没有 FR"));
        assertEquals(0, fr.revenue().compareTo(new BigDecimal("999.00")),
                "FR 的营收应为 999.00，实际 " + fr.revenue());
    }

    @Test
    @DisplayName("按小时聚合：今天的单必须能被分桶（原来恒为空）")
    void hourlyAggregatesMustNotBeEmpty() {
        List<AnalyticsRepository.HourlyAggregate> rows = repository.getHourlyAggregates();

        assertFalse(rows.isEmpty(), "按小时聚合不应为空（H2 不认 CURDATE() 时会空）");
        long count = rows.stream().mapToLong(AnalyticsRepository.HourlyAggregate::orderCount).sum();
        assertEquals(2L, count, "今天应有 2 单");
    }

    /**
     * 「本月」的期望值 —— <b>必须跟着日历算</b>。
     *
     * <p>SQL 侧「本月」的口径是 {@code create_time >= 当月 1 号 00:00}（无上界），
     * 所以「昨天那一单」到底算不算本月，取决于<b>今天是不是本月 1 号</b>。
     * → 把期望值写死成 {@code 350.00}，就等于在<b>每月 1 号</b>那天埋一颗新的时间炸弹
     * （和 {@code now.minusHours(1)} 同一类病：断言依赖「跑测试的那一刻」）。
     */
    private static BigDecimal expectedMonthSales() {
        // 📌 **用固定日期**，不用 LocalDate.now() —— 期望值必须跟着「被测对象眼里的今天」走
        LocalDate today = FIXED_TODAY;
        BigDecimal expected = new BigDecimal("300.00");   // 今天的两单
        if (isSameMonth(today.minusDays(1), today)) {
            expected = expected.add(new BigDecimal("50.00"));   // 昨天也在本月
        }
        return expected;
    }

    private static boolean isSameMonth(LocalDate a, LocalDate b) {
        return a.getYear() == b.getYear() && a.getMonthValue() == b.getMonthValue();
    }

    @Test
    @DisplayName("回归：种子里「今天的两单」必须真的落在今天（防止再写回 now.minusHours(1)）")
    void seededTodayOrdersMustReallyBeToday() {
        // 📌 直接查库核对种子落在哪一天 → 不管将来种子怎么改，这条断言都抓得住
        // 📌 **用 FIXED_TODAY**，不用 LocalDate.now() → 查的必须是「被测对象眼里的今天」
        Integer todayCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM erp_order.t_order WHERE DATE(create_time) = DATE(?) AND deleted = 0",
                Integer.class, FIXED_TODAY);
        Integer yesterdayCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM erp_order.t_order WHERE DATE(create_time) = DATE(?) AND deleted = 0",
                Integer.class, FIXED_TODAY.minusDays(1));
        Integer prevMonthCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM erp_order.t_order WHERE DATE(create_time) < ? AND deleted = 0",
                Integer.class, FIXED_TODAY.withDayOfMonth(1));

        assertEquals(2, todayCount,
                "今天必须有 2 单 —— 若种子改回 now.minusHours(1)，00:00~00:59 跑就会变成 1 单");
        assertEquals(1, yesterdayCount, "昨天必须正好 1 单");
        // 📌 「1 号之前」的单数**也会随「今天是不是本月 1 号」变**：
        //    今天是 1 号时，「昨天那单」也落在上月 → 2 单；否则只有「上月那单」→ 1 单。
        int expectedBeforeMonth = 1 + (FIXED_TODAY.getDayOfMonth() == 1 ? 1 : 0);
        assertEquals(expectedBeforeMonth, prevMonthCount,
                "本月 1 号之前应有 " + expectedBeforeMonth + " 单（验证「本月」不会被它污染）");
    }

    @Test
    @DisplayName("按周聚合：折周后仍有数据（原来恒为空）")
    void weeklyAggregatesMustNotBeEmpty() {
        LocalDate start = FIXED_TODAY.minusDays(30);
        LocalDate end = FIXED_TODAY.plusDays(1);
        List<AnalyticsRepository.WeeklyAggregate> rows = repository.getWeeklyAggregates(start, end);

        assertFalse(rows.isEmpty(), "按周聚合不应为空（H2 不认 DATE_SUB(... WEEKDAY ...) 时会空）");
        BigDecimal revenue = rows.stream()
                .map(AnalyticsRepository.WeeklyAggregate::revenue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertTrue(revenue.compareTo(BigDecimal.ZERO) > 0, "周聚合营收应大于 0，实际 " + revenue);
    }

    @Test
    @DisplayName("平台聚合 + Top 商品：跨 schema JOIN 也要真跑得通")
    void crossSchemaJoinsMustWork() {
        var platforms = repository.getPlatformAggregates(FIXED_TODAY.minusDays(30),
                FIXED_TODAY.plusDays(1));
        assertFalse(platforms.isEmpty(), "平台聚合不应为空");
        assertTrue(platforms.stream().anyMatch(p -> "AMAZON".equals(p.platform())),
                "应聚合出 AMAZON 平台");

        var top = repository.getTopProducts(10);
        assertFalse(top.isEmpty(), "Top 商品不应为空");
        // ⚠️ `getTopProducts(int)` 是**全时段**口径（SQL 里没有时间过滤）
        // → 营收最高的是上月那单 SKU-004（999.00），不是今天的 SKU-002。
        assertEquals("SKU-004", top.get(0).sku(), "全时段营收第一应是 SKU-004（999.00）");
        assertEquals(0, top.get(0).revenue().compareTo(new BigDecimal("999.00")),
                "SKU-004 营收应为 999.00，实际 " + top.get(0).revenue());
        assertTrue(top.stream().anyMatch(p -> "SKU-001".equals(p.sku())), "应包含 SKU-001");
        assertEquals("无线耳机", top.stream().filter(p -> "SKU-001".equals(p.sku()))
                .findFirst().orElseThrow().productName(), "商品名应从 erp_product 关联出来");
    }

    @Test
    @DisplayName("⚠️ 反向验证：旧方言在 H2 上必须抛异常（证明这个环境真能抓到原缺陷）")
    void legacyDialectMustFailOnH2() {
        // 原缺陷 1：DATE_FORMAT
        assertThrows(Exception.class, () -> jdbcTemplate.queryForObject(
                "SELECT DATE_FORMAT(CURDATE(), '%Y-%m-01')", String.class));
        // 原缺陷 2：INTERVAL 算术式
        assertThrows(Exception.class, () -> jdbcTemplate.queryForObject(
                "SELECT CURDATE() - INTERVAL 1 DAY", String.class));
        // 原缺陷 3：DATE_SUB + WEEKDAY
        assertThrows(Exception.class, () -> jdbcTemplate.queryForObject(
                "SELECT DATE_SUB(DATE(CURRENT_TIMESTAMP), INTERVAL WEEKDAY(CURRENT_TIMESTAMP) DAY)",
                String.class));
    }
}
