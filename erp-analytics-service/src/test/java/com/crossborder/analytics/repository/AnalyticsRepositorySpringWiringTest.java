package com.crossborder.analytics.repository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 🔴 **回归：生产代码把时钟做成可注入之后，Spring 容器还建得起来吗？**
 *
 * <p>📌 <b>为什么必须有这个测试</b>（2026-12-01 实测踩到的坑）：</p>
 * <p>本轮把 {@code AnalyticsRepository} 改成<b>两个构造器</b>：</p>
 * <pre>
 *   public AnalyticsRepository(JdbcTemplate jdbcTemplate)          → 容器走这个（系统时钟）
 *   public AnalyticsRepository(JdbcTemplate jdbcTemplate, Clock c) → 测试走这个（固定时钟）
 * </pre>
 * <p>原因：Spring 容器里<b>没有</b> {@code Clock} bean（除非显式声明）→
 * 只留一个 {@code (JdbcTemplate, Clock)} 构造器的话，容器启动直接
 * {@code NoSuchBeanDefinitionException}。</p>
 *
 * <p>🔴 <b>但「两个构造器」这件事本身是有风险的</b>：</p>
 * <p>Spring 4.3 之前，<b>一个类有多个构造器且都没标 {@code @Autowired}</b> → 容器不知道用哪个
 * → 启动直接报错。Spring 4.3+ 改成「有唯一带注解的构造器就用它，没有就用无参构造器」
 * → 所以本类的 {@code @Autowired} 标注<b>必须真的生效</b>，否则容器行为不确定。</p>
 *
 * <p>📌 <b>为什么这个模块以前测不到</b>：本模块<b>一个 {@code @SpringBootTest} 都没有</b>
 * → 全部测试都是<b>手工 new</b> 出来的 → <b>容器接线从来没被验证过</b>
 * → 我这次改了构造器签名，如果它写错了，<b>所有单测照样全绿</b>，
 * 而<b>服务启动就挂</b> → 「编译通过 + 单测全绿」但**服务起不来**。</p>
 *
 * <p>✅ 所以这里用 {@link AnnotationConfigApplicationContext} 起一个<b>最小容器</b>，
 * 只放一个 {@link JdbcTemplate} bean → 逼 Spring 走「注入构造器」这条路 →
 * <b>构造器接线错了，这里立刻红</b>。</p>
 */
class AnalyticsRepositorySpringWiringTest {

    /**
     * 最小容器配置 —— 只提供一个 {@link JdbcTemplate} bean。
     *
     * <p>📌 <b>刻意不提供 {@code Clock} bean</b>：这正是本测试要验证的场景
     * （容器里<b>没有</b> Clock → 容器必须走单参构造器 → 用系统时钟）。
     * 如果哪天有人「好心」加了个 Clock bean，这里依然能跑
     * （单参构造器有 {@code @Autowired}，会优先用它）。
     */
    @Configuration
    static class MinimalJdbcConfig {

        @Bean
        JdbcTemplate jdbcTemplate() {
            // 📌 只需要一个**建得出来**的 JdbcTemplate —— 本测试不查 SQL，
            // 只验证「容器能不能把这个 Repository 装配起来」。
            // 用 H2 的内存库（driver 在 test classpath 上）。
            org.springframework.jdbc.datasource.SimpleDriverDataSource ds =
                    new org.springframework.jdbc.datasource.SimpleDriverDataSource();
            ds.setDriverClass(org.h2.Driver.class);
            ds.setUrl("jdbc:h2:mem:wiring_" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
            ds.setUsername("sa");
            ds.setPassword("");
            return new JdbcTemplate(ds);
        }
    }

    /**
     * 🔴 **回归：容器必须能用「单参构造器」把 Repository 装配起来。**
     *
     * <p>📌 <b>断言三层</b>（缺一层就有一类缺陷漏过去）：</p>
     * <ol>
     *   <li>bean <b>拿得到</b> → 构造器接线没写错（多构造器 + 没标注 = 启动报错）；</li>
     *   <li>bean <b>不是 null</b>；</li>
     *   <li>bean 的 <b>时钟是系统时钟</b>（不是 null、不是固定的 12-31）
     *       → 证明单参构造器真的给了默认值。</li>
     * </ol>
     */
    @Test
    @DisplayName("回归：Spring 容器必须能用单参构造器装配 AnalyticsRepository（没有 Clock bean 也不许挂）")
    void containerMustWireRepositoryWithoutClockBean() {
        // 📌 **必须用 `register(AnalyticsRepository.class)` 而不是 `scan()`**：
        //    `scan()` 会把**整个 erp-analytics 包**都扫进来 → 拖进一堆 Bean 依赖
        //    （Nacos / Redis / MySQL 数据源…）→ 这个「最小容器」就不最小了，
        //    而且它测的就不再是「构造器接线对不对」，而是「整个应用能不能起」。
        //    → 显式 `register` 目标类 = **只**验证「Spring 能不能用构造器装配它」。
        //
        // 📌 **必须用无参构造器 + 手动 `refresh()`**：
        //    `new AnnotationConfigApplicationContext(SomeClass.class)` **当场就 refresh 了**
        //    → 再调一次 `refresh()` 直接抛
        //    「GenericApplicationContext does not support multiple refresh attempts」。
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(MinimalJdbcConfig.class);
            ctx.register(AnalyticsRepository.class);
            ctx.refresh();

            // ① 容器必须能装配出来 —— 构造器接线错了这里直接抛异常
            AnalyticsRepository repo = ctx.getBean(AnalyticsRepository.class);
            assertNotNull(repo, "容器必须能装配出 AnalyticsRepository");

            // ② 单参构造器必须给 Clock 一个**非 null 的默认值**
            //    （null 会让第一次调 today() 直接 NPE —— 而且是在生产环境才暴露）
            Clock wired = readClock(repo);
            assertNotNull(wired, "容器装配出来的 Repository 必须持有非 null 的 Clock");

            // ③ 它必须是**系统时钟**（能在「现在」跑起来），而不是某个固定日期
            //    —— 固定时钟是**测试专用**的，生产用固定时钟 = 看板永远停在过去
            LocalDate systemToday = LocalDate.now(wired);
            LocalDate realToday = LocalDate.now();
            assertTrue(Math.abs(java.time.temporal.ChronoUnit.DAYS.between(systemToday, realToday)) <= 1,
                    "容器里的 Clock 必须是系统时钟（现在=" + realToday + "），"
                            + "但实际是 " + systemToday + " → 固定时钟只允许测试用");
        }
    }

    /**
     * 🔴 **回归：多构造器的类必须标注 {@code @Autowired}。**
     *
     * <p>📌 <b>怎么验</b>：反射读 {@code AnalyticsRepository} 的构造器 → 确认<b>恰好有一个</b>
     * 带 {@code @Autowired} 注解 → 否则 Spring 的构造器选择行为就不确定
     * （4.3 之前直接启动报错；4.3+ 会退到「无参构造器」→ 而本类没有无参构造器 → 仍报错）。</p>
     *
     * <p>📌 **为什么要单独测**：上面那条「容器能装配」在<b>只加一个</b>构造器时也会过
     * → 单独这条才把「<b>恰好一个</b> @Autowired」钉死。</p>
     */
    @Test
    @DisplayName("回归：多构造器的 Repository 必须恰好有一个 @Autowired 构造器")
    void exactlyOneConstructorMustBeAutowired() {
        long autowiredCtors = java.util.Arrays.stream(
                        AnalyticsRepository.class.getDeclaredConstructors())
                .filter(c -> c.isAnnotationPresent(Autowired.class))
                .count();

        assertEquals(1L, autowiredCtors,
                "AnalyticsRepository 有 " + AnalyticsRepository.class.getDeclaredConstructors().length
                        + " 个构造器，但带 @Autowired 的只有 " + autowiredCtors
                        + " 个 —— Spring 的构造器选择会变得不确定（必须恰好 1 个）");

        // 📌 顺带确认「单参」那个才是被标注的那个（容器没有 Clock bean → 必须走它）
        boolean singleArgIsAutowired = java.util.Arrays.stream(
                        AnalyticsRepository.class.getDeclaredConstructors())
                .filter(c -> c.isAnnotationPresent(Autowired.class))
                .allMatch(c -> c.getParameterCount() == 1);
        assertTrue(singleArgIsAutowired,
                "被 @Autowired 标注的必须是**单参**（JdbcTemplate）那个构造器 —— "
                        + "容器里没有 Clock bean，走双参构造器会 NoSuchBeanDefinitionException");
    }

    /**
     * 反射读出 Repository 持有的 Clock。
     *
     * <p>📌 为什么用反射：{@code clock} 是 private final 字段，
     * 没有公开的 getter（暴露它反而会让人绕过注入直接改）。</p>
     */
    private static Clock readClock(AnalyticsRepository repo) {
        try {
            java.lang.reflect.Field f = AnalyticsRepository.class.getDeclaredField("clock");
            f.setAccessible(true);
            return (Clock) f.get(repo);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("读不到 AnalyticsRepository.clock 字段 —— "
                    + "字段名/类型改了？生产代码的可注入时钟契约被破坏了", e);
        }
    }
}
