package com.crossborder.inventoryprediction.service.impl;

import com.crossborder.inventoryprediction.dto.InventoryTurnoverVO;
import com.crossborder.inventoryprediction.entity.Inventory;
import com.crossborder.inventoryprediction.entity.InventoryTurnover;
import com.crossborder.inventoryprediction.entity.SalesHistory;
import com.crossborder.inventoryprediction.repository.InventoryRepository;
import com.crossborder.inventoryprediction.repository.InventoryTurnoverRepository;
import com.crossborder.inventoryprediction.repository.SalesHistoryRepository;
import com.crossborder.inventoryprediction.service.InventoryTurnoverService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 库存周转率服务实现（写路径）
 *
 * <p>📌 **2026-12-03 新增**：见 {@link InventoryTurnoverService} 的说明 ——
 * {@code inventory_turnover} 表有完整 DDL（连索引和唯一键都设计好了），
 * 却**没有任何一行代码往里写** → 表永远是空的。</p>
 *
 * <p>📌 **周转率口径**（与 {@code InventoryPredictionServiceImpl.calculateInventoryTurnover}
 * 同源，避免两个接口算出两个数）：</p>
 * <pre>
 *   周转率 = 统计区间内的总销量 / 平均库存
 *   平均库存 = 当前库存（各仓库 quantity 之和）—— 本模块只维护**当前**库存快照，
 *              没有历史库存表 → 只能取当前值，**不编造历史库存曲线**
 *   库存天数 = 平均库存 / 日均销量（按区间实际有销量的天数算）
 * </pre>
 *
 * <p>📌 **为什么不用 {@code Random} 造库存**：这个模块 2026-11-14 已经把
 * 「随机造销量 / 随机造库存」改成了真查表（规则 72）。回退到随机数等于**倒退**。</p>
 */
@Slf4j
@Service
public class InventoryTurnoverServiceImpl implements InventoryTurnoverService {

    /** 周转率保留 4 位小数（与 DDL 的 {@code DECIMAL(10,4)} 一致） */
    private static final int RATE_SCALE = 4;

    /** 平均库存保留 2 位小数（与 DDL 的 {@code DECIMAL(10,2)} 一致） */
    private static final int AVG_SCALE = 2;

    /** 销售额保留 2 位小数（与 DDL 的 {@code DECIMAL(10,2)} 一致） */
    private static final int AMOUNT_SCALE = 2;

    /**
     * 📌 **时钟可注入**：统计区间是「最近 N 天」，如果用 {@code LocalDate.now()}
     * 直接写死，测试就会**随日历漂移**（第 35 / 84 道闸门查的那类时间炸弹）。
     * → 这里注入 {@link Clock}，测试传固定时钟 → 结果可复现。
     */
    private final Clock clock;

    private final InventoryRepository inventoryRepository;
    private final SalesHistoryRepository salesHistoryRepository;
    private final InventoryTurnoverRepository turnoverRepository;

    /**
     * 📌 **容器注入用系统时钟、测试用固定时钟** ——
     * Spring 容器里**没有** {@code Clock} bean（除非显式声明），
     * 只留一个 {@code (Clock, ...)} 构造器 → 容器启动直接失败。
     * → 与 {@code AnalyticsRepository} 同一套写法。
     */
    public InventoryTurnoverServiceImpl(InventoryRepository inventoryRepository,
                                        SalesHistoryRepository salesHistoryRepository,
                                        InventoryTurnoverRepository turnoverRepository) {
        this(inventoryRepository, salesHistoryRepository, turnoverRepository, Clock.systemDefaultZone());
    }

    public InventoryTurnoverServiceImpl(InventoryRepository inventoryRepository,
                                        SalesHistoryRepository salesHistoryRepository,
                                        InventoryTurnoverRepository turnoverRepository,
                                        Clock clock) {
        this.inventoryRepository = inventoryRepository;
        this.salesHistoryRepository = salesHistoryRepository;
        this.turnoverRepository = turnoverRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public TurnoverRoundResult calculateAndPersistTurnover(int periodDays) {
        int period = periodDays <= 0 ? 30 : periodDays;
        LocalDate endDate = LocalDate.now(clock);
        LocalDate startDate = endDate.minusDays(period - 1L);

        TurnoverRoundResult result = new TurnoverRoundResult();
        result.setPeriodDays(period);

        List<Long> productIds = getMonitoredProductIds();
        result.setMonitoredProducts(productIds.size());

        if (productIds.isEmpty()) {
            // 📌 没有库存记录 → 如实说「没有可计算对象」，**不编数字**
            result.setSkippedReason("库存表没有任何产品记录 → 无可计算对象");
            log.warn("⏭️ 周转率任务：库存表没有产品记录 → 本轮不产生数据（不编造）");
            return result;
        }

        int rows = 0;
        int withoutHistory = 0;
        for (Long productId : productIds) {
            try {
                if (persistTurnover(productId, startDate, endDate, period)) {
                    rows++;
                } else {
                    withoutHistory++;
                }
            } catch (Exception e) {
                // 📌 单个产品失败**不拖垮整轮** —— 记日志、继续下一个（规则 41）
                log.warn("⚠️ 周转率任务：产品 {} 处理失败（已跳过）: {}", productId, e.getMessage());
            }
        }
        result.setTurnoverRows(rows);
        result.setProductsWithoutHistory(withoutHistory);

        log.info("✅ 周转率计算完成 - 产品数: {}, 写入行数: {}, 无历史: {}",
                productIds.size(), rows, withoutHistory);
        return result;
    }

    @Override
    public List<InventoryTurnoverVO> getTurnoverHistory(Long productId, int limit) {
        if (productId == null) {
            return List.of();
        }
        int max = limit <= 0 ? 20 : Math.min(limit, 200);
        List<InventoryTurnover> rows = turnoverRepository.findByProductIdOrderByEndDateDesc(productId);
        List<InventoryTurnoverVO> out = new ArrayList<>();
        for (InventoryTurnover row : rows) {
            if (out.size() >= max) {
                break;
            }
            out.add(toVO(row));
        }
        return out;
    }

    // ========== 私有方法 ==========

    /**
     * 算一个产品的周转率并落库。
     *
     * @return true = 写了行；false = **没有销售历史**，因此**不写行**
     */
    private boolean persistTurnover(Long productId, LocalDate startDate, LocalDate endDate, int period) {
        List<SalesHistory> history =
                salesHistoryRepository.findRecentSales(productId, startDate);
        if (history == null || history.isEmpty()) {
            // 📌 **没数据 ≠ 销量为 0** —— 写一行「销量 0、周转率 0」会让读表的人
            //    以为「这个产品卖不动」，而真相是「**没有记录**」（规则 43/56）
            log.warn("⏭️ 产品 {} 在 {} ~ {} 没有销售历史 → 不写周转率行（不编造「周转率为 0」）",
                    productId, startDate, endDate);
            return false;
        }

        long totalQuantity = 0L;
        BigDecimal totalAmount = BigDecimal.ZERO;
        int daysWithSales = 0;
        for (SalesHistory row : history) {
            if (row.getSalesQuantity() != null) {
                totalQuantity += row.getSalesQuantity();
            }
            if (row.getSalesAmount() != null) {
                totalAmount = totalAmount.add(row.getSalesAmount());
            }
            // 📌 只有**真的卖出去了**的那天才算「有销量的一天」——
            //    分母用区间总天数会把「没上架」的日子也算成滞销。
            if (row.getSalesQuantity() != null && row.getSalesQuantity() > 0) {
                daysWithSales++;
            }
        }

        int avgInventory = currentStock(productId);
        BigDecimal avgInventoryDecimal = BigDecimal.valueOf(avgInventory).setScale(AVG_SCALE, RoundingMode.HALF_UP);
        BigDecimal rate = avgInventory == 0
                ? BigDecimal.ZERO.setScale(RATE_SCALE, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(totalQuantity)
                        .divide(BigDecimal.valueOf(avgInventory), RATE_SCALE, RoundingMode.HALF_UP);

        // 库存天数 = 平均库存 / 日均销量（按**有销量的天数**算日均）
        Integer inventoryDays = null;
        if (daysWithSales > 0 && avgInventory > 0) {
            BigDecimal dailySales = BigDecimal.valueOf(totalQuantity)
                    .divide(BigDecimal.valueOf(daysWithSales), 4, RoundingMode.HALF_UP);
            if (dailySales.signum() > 0) {
                inventoryDays = avgInventoryDecimal
                        .divide(dailySales, 0, RoundingMode.HALF_UP)
                        .intValue();
            }
        }

        // 📌 唯一键 uk_product_period → 同产品同区间**更新**而不是插第二行
        InventoryTurnover row = turnoverRepository
                .findByProductIdAndStartDateAndEndDate(productId, startDate, endDate)
                .orElseGet(InventoryTurnover::new);
        row.setProductId(productId);
        row.setCalculationPeriodDays(period);
        row.setTurnoverRate(rate);
        row.setAvgInventory(avgInventoryDecimal);
        row.setTotalSalesQuantity(totalQuantity);
        row.setTotalSalesAmount(totalAmount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
        row.setInventoryDays(inventoryDays);
        row.setStartDate(startDate);
        row.setEndDate(endDate);
        if (row.getCreateTime() == null) {
            row.setCreateTime(LocalDateTime.now(clock));
        }
        turnoverRepository.save(row);
        return true;
    }

    /**
     * 当前库存（各仓库 {@code quantity} 之和）—— <b>真查 inventory 表</b>。
     *
     * <p>📌 查不到时返回 0 → 周转率写 0（而不是抛异常打断整轮）。
     * 「库存为 0」和「库存查不到」在这个口径下等价：都意味着<b>没有库存可周转</b>。</p>
     */
    private int currentStock(Long productId) {
        List<Inventory> rows = inventoryRepository.findByProductId(productId);
        if (rows == null || rows.isEmpty()) {
            log.warn("产品 {} 没有库存记录 → 周转率按平均库存 0 计算", productId);
            return 0;
        }
        int total = 0;
        for (Inventory inv : rows) {
            total += inv.getQuantity() == null ? 0 : inv.getQuantity();
        }
        return total;
    }

    /**
     * 受监控的产品ID —— <b>真查库存表</b>（不是写死的 {@code List.of(1L..5L)}）。
     *
     * <p>📌 写死 ID 列表的问题：库存表里没这些产品时，每轮都在「抓空气」，
     * 而日志会说「没有需要监控的产品」→ <b>看起来一切正常，实际什么都没做</b>
     * （规则 55：闸门判据必须匹配代码实际怎么写）。</p>
     */
    private List<Long> getMonitoredProductIds() {
        Set<Long> ids = new LinkedHashSet<>();
        for (Inventory inv : inventoryRepository.findAll()) {
            if (inv.getProductId() != null) {
                ids.add(inv.getProductId());
            }
        }
        return new ArrayList<>(ids);
    }

    private InventoryTurnoverVO toVO(InventoryTurnover row) {
        return InventoryTurnoverVO.builder()
                .id(row.getId())
                .productId(row.getProductId())
                .calculationPeriodDays(row.getCalculationPeriodDays())
                .turnoverRate(row.getTurnoverRate())
                .avgInventory(row.getAvgInventory())
                .totalSalesQuantity(row.getTotalSalesQuantity())
                .totalSalesAmount(row.getTotalSalesAmount())
                .inventoryDays(row.getInventoryDays())
                .startDate(row.getStartDate())
                .endDate(row.getEndDate())
                .createTime(row.getCreateTime())
                .build();
    }
}
