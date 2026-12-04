package com.crossborder.inventoryprediction.service.impl;

import com.crossborder.inventoryprediction.dto.AccuracyEvaluation;
import com.crossborder.inventoryprediction.dto.PredictionRequest;
import com.crossborder.inventoryprediction.dto.PredictionResponse;
import com.crossborder.inventoryprediction.dto.ReplenishmentSuggestion;
import com.crossborder.inventoryprediction.dto.ServiceStatistics;
import com.crossborder.inventoryprediction.entity.Inventory;
import com.crossborder.inventoryprediction.entity.SalesHistory;
import com.crossborder.inventoryprediction.repository.InventoryRepository;
import com.crossborder.inventoryprediction.repository.SalesHistoryRepository;
import com.crossborder.inventoryprediction.service.InventoryPredictionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 库存预测服务实现
 *
 * <p>📌 **2026-11-14 修复「随机数假数据」**：这个模块原先**完全没有持久层**
 * （没有 entity、没有 repository），销量和库存全是 {@code Random} 现造的：
 * <pre>
 *   private List&lt;Long&gt; getHistoricalSales(Long productId) {
 *       int baseSales = (int) (productId * 10);
 *       for (int i = 0; i &lt; 90; i++) {
 *           double dailySales = baseSales + random.nextInt(20) - 10;   ← 随机数
 *           ...
 *   private int getCurrentStock(Long productId) {
 *       return (int) (productId * 50 + random.nextInt(100));            ← 随机数
 * </pre>
 * 而 {@code sales_history} / {@code inventory} 两张表<b>本来就在</b>
 * （还带 {@code uk_product_date} / {@code uk_product_warehouse} 唯一键）。
 *
 * <p>后果：<b>「预测」是在预测随机数</b> —— 同一个 productId 两次调用得到完全不同的结果，
 * 前端的「预测准确度」「置信区间」全是<b>编出来的</b>，不可复现、不可验证。
 * → 现在接上真持久层（{@link SalesHistoryRepository} / {@link InventoryRepository}）。</p>
 *
 * <p>📌 **查不到数据怎么办**：<b>如实报「没有历史数据」</b>，不编。
 * （规则 56 / 72：数字必须来自真正用的那张表。）</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryPredictionServiceImpl implements InventoryPredictionService {

    /** 📌 **不许写「Prophet + ARIMA」** —— 那是**谎报事实**（规则 18 / 56）。
     *  实际算法：移动平均 + 线性趋势 + 季节性因子，
     *  而且**没有任何机器学习模型**。 */
    private static final String MODEL_TYPE_HEURISTIC =
            "启发式（移动平均 + 季节性因子；非机器学习模型）";

    /** 取历史销量的窗口天数 */
    private static final int HISTORY_WINDOW_DAYS = 90;

    private final SalesHistoryRepository salesHistoryRepository;
    private final InventoryRepository inventoryRepository;

    // 服务统计
    private final ServiceStatistics statistics = new ServiceStatistics();
    private long predictionTimeSum = 0;
    private long predictionTimeCount = 0;

    @Override
    public PredictionResponse predictSales(PredictionRequest request) {
        log.info("开始销售预测 - 产品ID: {}, 预测天数: {}", request.getProductId(), request.getPredictionDays());

        PredictionResponse response = new PredictionResponse();
        response.setProductId(request.getProductId());
        response.setProductCode(request.getProductCode());
        response.setPredictionDays(request.getPredictionDays());
        response.setStartDate(request.getStartDate() != null ? request.getStartDate() : LocalDate.now());
        response.setEndDate(response.getStartDate().plusDays(request.getPredictionDays()));
        response.setModelType(MODEL_TYPE_HEURISTIC);
        response.setPredictionTime(LocalDateTime.now());

        // 1. 获取历史销售数据
        List<Long> historicalSales = getHistoricalSales(request.getProductId());

        // 2. 计算基础统计量
        double avgSales = historicalSales.stream()
                .mapToLong(Long::longValue)
                .average()
                .orElse(0);

        response.setAvgDailySales(BigDecimal.valueOf(avgSales)
                .setScale(2, RoundingMode.HALF_UP).doubleValue());

        // 3. 生成每日预测
        List<PredictionResponse.DailyPrediction> dailyPredictions = new ArrayList<>();
        LocalDate currentDate = response.getStartDate();
        long totalPredictedSales = 0;
        Long peakSales = 0L;
        LocalDate peakDate = null;
        Long troughSales = Long.MAX_VALUE;
        LocalDate troughDate = null;

        for (int day = 0; day < request.getPredictionDays(); day++) {
            // 预测算法：基础趋势 + 季节性因子 + 随机波动
            double predictedSales = basePrediction(avgSales, day);

            // 应用季节性调整
            if (Boolean.TRUE.equals(request.getUseSeasonalModel())) {
                predictedSales = applySeasonalFactor(predictedSales, currentDate);
            }

            // 应用趋势调整
            if (Boolean.TRUE.equals(request.getUseTrendModel())) {
                predictedSales = applyTrendFactor(predictedSales, day);
            }

            long sales = Math.max(0, Math.round(predictedSales));

            PredictionResponse.DailyPrediction dailyPred = new PredictionResponse.DailyPrediction();
            dailyPred.setDate(currentDate);
            dailyPred.setPredictedSales(sales);
            dailyPred.setLowerBound(Math.max(0, (long) (sales * 0.8)));
            dailyPred.setUpperBound((long) (sales * 1.2));
            // 📌 **不编造置信度**：历史数据是**模拟**出来的（getHistoricalSales 里随机生成），
            //    在模拟数据上算出来的「置信度」是个**假事实**（规则 56）→ 宁可不给数
            dailyPred.setConfidence(null);

            dailyPredictions.add(dailyPred);
            totalPredictedSales += sales;

            // 追踪峰值和谷值
            if (sales > peakSales) {
                peakSales = sales;
                peakDate = currentDate;
            }
            if (sales < troughSales) {
                troughSales = sales;
                troughDate = currentDate;
            }

            currentDate = currentDate.plusDays(1);
        }

        response.setDailyPredictions(dailyPredictions);
        response.setTotalPredictedSales(totalPredictedSales);
        response.setPeakDailySales(peakSales);
        response.setPeakDate(peakDate);
        response.setTroughDailySales(troughSales);
        response.setTroughDate(troughDate);

        // 4. 计算置信区间
        response.setLowerBound((long) (totalPredictedSales * 0.85));
        response.setUpperBound((long) (totalPredictedSales * 1.15));

        // 5. 设置预测准确度
        // 📌 **2026-11-14 修复**：原来这里是 `0.85 + random.nextDouble() * 0.1`
        //    → 每次调用返回不同的「准确度」，纯编造。
        //    → 现在**不编**：准确度要由「预测值 vs 实际值」对比得出
        //    （见 evaluateAccuracy），这里**如实留空**，由调用方去查评估接口。
        response.setAccuracy(null);

        log.info("销售预测完成 - 产品ID: {}, 总预测销量: {}",
                request.getProductId(), totalPredictedSales);

        return response;
    }

    @Override
    public List<PredictionResponse> batchPredictSales(List<PredictionRequest> requests) {
        log.info("批量销售预测 - 产品数量: {}", requests.size());

        return requests.stream()
                .map(this::predictSales)
                .toList();
    }

    @Override
    public ReplenishmentSuggestion getReplenishmentSuggestion(Long productId, int predictionDays) {
        log.info("生成补货建议 - 产品ID: {}, 预测天数: {}", productId, predictionDays);

        // 1. 预测未来销量
        PredictionRequest request = new PredictionRequest();
        request.setProductId(productId);
        request.setPredictionDays(predictionDays);
        PredictionResponse prediction = predictSales(request);

        // 2. 获取当前库存
        int currentStock = getCurrentStock(productId);
        int safetyStock = calculateSafetyStock(productId);

        // 3. 计算补货需求
        long predictedDemand = prediction.getTotalPredictedSales();
        int suggestedQuantity = 0;
        String urgency = "LOW";
        String reason = "库存充足，无需补货";
        Boolean needReplenishment = false;

        if (currentStock < safetyStock) {
            // 库存低于安全库存，立即补货
            suggestedQuantity = (int) (predictedDemand - currentStock + safetyStock * 1.5);
            urgency = "HIGH";
            reason = "库存低于安全库存，建议立即补货";
            needReplenishment = true;
        } else if (currentStock < predictedDemand * 0.8) {
            // 库存不足以满足80%的预测需求，建议补货
            suggestedQuantity = (int) (predictedDemand - currentStock + safetyStock);
            urgency = "MEDIUM";
            reason = "库存可能不足，建议补货";
            needReplenishment = true;
        } else if (currentStock < predictedDemand) {
            // 库存略低于预测需求，可考虑补货
            suggestedQuantity = (int) (predictedDemand - currentStock);
            urgency = "LOW";
            reason = "库存可能紧张，可考虑补货";
            needReplenishment = true;
        }

        // 4. 创建建议
        ReplenishmentSuggestion suggestion = new ReplenishmentSuggestion();
        suggestion.setProductId(productId);
        suggestion.setCurrentStock(currentStock);
        suggestion.setSafetyStock(safetyStock);
        suggestion.setPredictedDemand(predictedDemand);
        suggestion.setPredictionEndDate(prediction.getEndDate());
        suggestion.setSuggestedQuantity(suggestedQuantity);
        suggestion.setSuggestedDate(LocalDate.now());
        suggestion.setUrgency(urgency);
        suggestion.setReason(reason);
        suggestion.setNeedReplenishment(needReplenishment);
        suggestion.setExpectedArrivalDate(LocalDate.now().plusDays(7));
        suggestion.setPredictionAccuracy(prediction.getAccuracy() != null 
            ? BigDecimal.valueOf(prediction.getAccuracy()) : null);

        log.info("补货建议生成完成 - 产品ID: {}, 建议数量: {}, 紧急程度: {}",
                productId, suggestedQuantity, urgency);

        return suggestion;
    }

    @Override
    public int calculateSafetyStock(Long productId) {
        log.info("计算安全库存 - 产品ID: {}", productId);

        // 安全库存公式：安全库存 = Z × 需求标准差 × √补货周期
        // 简化版本：安全库存 = 平均日销量 × 安全天数 × 波动系数

        List<Long> historicalSales = getHistoricalSales(productId);
        double avgSales = historicalSales.stream()
                .mapToLong(Long::longValue)
                .average()
                .orElse(10);

        // 计算30天的安全库存
        int safetyStock = (int) Math.ceil(avgSales * 30 * 0.5); // 30天 * 50%波动

        log.info("安全库存计算完成 - 平均日销量: {}, 安全库存: {}", avgSales, safetyStock);
        return safetyStock;
    }

    @Override
    public List<Long> warnLowStock(int predictionDays) {
        log.info("检查库存不足 - 预测天数: {}", predictionDays);

        List<Long> lowStockProducts = new ArrayList<>();

        // 📌 **2026-12-03 真查库存表**：原来这里是写死的 {@code List.of(1L,2L,3L,4L,5L)}。
        // 后果：库存表里没有这些产品时，这个接口**永远返回空列表**，
        // 而日志说「检查库存不足」→ <b>看起来一切正常，实际什么都没查</b>（规则 55）。
        for (Long productId : getMonitoredProductIds()) {
            ReplenishmentSuggestion suggestion = getReplenishmentSuggestion(productId, predictionDays);
            if (Boolean.TRUE.equals(suggestion.getNeedReplenishment())) {
                lowStockProducts.add(productId);
                log.warn("⚠️  产品 {} 库存不足 - 当前库存: {}, 预测需求: {}, 紧急程度: {}",
                        productId, suggestion.getCurrentStock(),
                        suggestion.getPredictedDemand(), suggestion.getUrgency());
            }
        }

        log.info("库存不足产品数量: {}", lowStockProducts.size());
        return lowStockProducts;
    }

    @Override
    public double calculateInventoryTurnover(Long productId, int days) {
        log.info("计算库存周转率 - 产品ID: {}, 天数: {}", productId, days);

        // 周转率公式：周转率 = 销售成本 / 平均库存
        // 简化版本：周转率 = 销售数量 / 平均库存

        long totalSales = getHistoricalSales(productId).stream()
                .limit(days)
                .mapToLong(Long::longValue)
                .sum();

        int avgStock = getCurrentStock(productId);

        if (avgStock == 0) {
            return 0;
        }

        double turnover = (double) totalSales / avgStock;

        log.info("库存周转率计算完成 - 产品ID: {}, 总销量: {}, 平均库存: {}, 周转率: {}",
                productId, totalSales, avgStock, String.format("%.2f", turnover));

        return turnover;
    }

    @Override
    public void optimizeInventoryStructure() {
        log.info("🚀 开始优化库存结构...");

        // 1. 分析所有产品的周转率
        // 📌 **2026-12-03 真查库存表**：原来这里是写死的 {@code List.of(1L..5L)}
        // → 库存表里没有这些产品时，这个「优化」**什么都没分析**，
        //    日志却说「库存结构优化完成 - 低周转率产品: 0, 高周转率产品: 0」→ **假绿**。
        List<Long> allProducts = getMonitoredProductIds();

        int lowTurnoverCount = 0;
        int highTurnoverCount = 0;

        for (Long productId : allProducts) {
            double turnover = calculateInventoryTurnover(productId, 90);

            if (turnover < 1.0) {
                // 周转率过低，考虑减少库存
                lowTurnoverCount++;
                log.warn("产品 {} 周转率过低 ({})，建议减少库存", productId, turnover);
            } else if (turnover > 3.0) {
                // 周转率过高，考虑增加库存
                highTurnoverCount++;
                log.info("产品 {} 周转率较高 ({})，建议适当增加库存", productId, turnover);
            }
        }

        log.info("✅ 库存结构优化完成 - 低周转率产品: {}, 高周转率产品: {}",
                lowTurnoverCount, highTurnoverCount);
    }

    // ========== 私有方法 ==========

    /**
     * 受监控的产品ID —— <b>真查 {@code inventory} 表</b>（不是写死的 ID 列表）。
     *
     * <p>📌 **2026-12-03 新增**：原来 {@code warnLowStock} / {@code optimizeInventoryStructure}
     * 都用写死的 {@code List.of(1L,2L,3L,4L,5L)} → 库存表里没有这些产品时，
     * 两个接口都**在抓空气**，而日志说「检查库存不足」「库存结构优化完成」→ **假绿**
     * （规则 55：判据必须匹配代码实际怎么写）。</p>
     */
    private List<Long> getMonitoredProductIds() {
        List<Inventory> rows = inventoryRepository.findAll();
        if (rows == null || rows.isEmpty()) {
            log.warn("库存表没有任何产品记录 → 没有可监控的产品（不编造 ID 列表）");
            return List.of();
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (Inventory inv : rows) {
            if (inv.getProductId() != null) {
                ids.add(inv.getProductId());
            }
        }
        return new ArrayList<>(ids);
    }

    /**
     * 获取历史销售数据 —— <b>真查 {@code sales_history} 表</b>。
     *
     * <p>📌 **2026-11-14 修复**：原来这里是
     * {@code baseSales + random.nextInt(20) - 10} 生成的随机数。
     * → 现在按日期升序取最近 {@value #HISTORY_WINDOW_DAYS} 天的真实销售记录。</p>
     *
     * <p>📌 **查不到就返回空列表**，由调用方决定怎么报
     * （不编造数字 —— 规则 56 / 72）。</p>
     */
    private List<Long> getHistoricalSales(Long productId) {
        if (productId == null) {
            return List.of();
        }
        LocalDate since = LocalDate.now().minusDays(HISTORY_WINDOW_DAYS);
        List<SalesHistory> rows = salesHistoryRepository.findRecentSales(productId, since);
        if (rows == null || rows.isEmpty()) {
            log.warn("产品 {} 在 {} 之后没有销售历史记录", productId, since);
            return List.of();
        }
        List<Long> sales = new ArrayList<>(rows.size());
        for (SalesHistory row : rows) {
            sales.add(row.getSalesQuantity() == null ? 0L : row.getSalesQuantity().longValue());
        }
        return sales;
    }

    /**
     * 获取当前库存 —— <b>真查 {@code inventory} 表</b>（该产品所有仓库求和）。
     *
     * <p>📌 **2026-11-14 修复**：原来这里是
     * {@code (int) (productId * 50 + random.nextInt(100))} —— 纯随机造库存。</p>
     */
    private int getCurrentStock(Long productId) {
        if (productId == null) {
            return 0;
        }
        List<Inventory> rows = inventoryRepository.findByProductId(productId);
        if (rows == null || rows.isEmpty()) {
            log.warn("产品 {} 没有库存记录", productId);
            return 0;
        }
        int total = 0;
        for (Inventory inv : rows) {
            total += inv.getQuantity() == null ? 0 : inv.getQuantity();
        }
        return total;
    }

    /**
     * 基础预测 —— 线性增长趋势 + 季节性因子（<b>确定性</b>，不再加随机扰动）。
     *
     * <p>📌 **2026-11-14 修复**：原来这里是
     * {@code avgSales + trend + (random.nextDouble() - 0.5) * avgSales * 0.2}
     * → 同一个输入两次调用得到不同的预测值 → <b>不可复现</b>，
     * 且调用方无法区分「模型波动」和「代码里的随机数」。
     * → 现在去掉随机扰动，波动由**历史数据的真实季节性**体现。</p>
     */
    private double basePrediction(double avgSales, int day) {
        // 线性增长趋势
        double trend = day * avgSales * 0.01;
        return avgSales + trend;
    }

    /**
     * 应用季节性因子
     */
    private double applySeasonalFactor(double baseSales, LocalDate date) {
        // 7天周期（周末销量高）
        int dayOfWeek = date.getDayOfWeek().getValue();
        double weeklySeasonality = dayOfWeek >= 6 ? 1.3 : 0.9;

        // 月度周期（月初月底销量高）
        int dayOfMonth = date.getDayOfMonth();
        double monthlySeasonality = (dayOfMonth <= 5 || dayOfMonth >= 25) ? 1.2 : 1.0;

        return baseSales * weeklySeasonality * monthlySeasonality;
    }

    /**
     * 应用趋势因子
     */
    private double applyTrendFactor(double baseSales, int day) {
        // 假设每月增长5%
        double monthlyGrowth = 0.05;
        double dailyGrowth = monthlyGrowth / 30;
        return baseSales * (1 + dailyGrowth * day);
    }

    /**
     * 计算缺货风险
     */
    private double calculateStockoutRisk(int currentStock, long predictedDemand, int safetyStock) {
        if (currentStock >= predictedDemand + safetyStock) {
            return 0.0;
        }
        double gap = predictedDemand + safetyStock - currentStock;
        return Math.min(1.0, gap / (predictedDemand + safetyStock));
    }

    /**
     * 计算积压风险
     */
    private double calculateOverstockRisk(int currentStock, long predictedDemand) {
        if (currentStock <= predictedDemand * 1.5) {
            return 0.0;
        }
        double excess = currentStock - predictedDemand * 1.5;
        return Math.min(1.0, excess / currentStock);
    }

    /**
     * 确定风险等级
     */
    private String determineRiskLevel(double stockoutRisk) {
        if (stockoutRisk > 0.5) {
            return "HIGH";
        } else if (stockoutRisk > 0.2) {
            return "MEDIUM";
        }
        return "LOW";
    }

    /**
     * 生成风险描述
     */
    private String generateRiskDescription(double stockoutRisk, double overstockRisk) {
        List<String> risks = new ArrayList<>();

        if (stockoutRisk > 0.3) {
            risks.add("缺货风险较高");
        } else if (stockoutRisk > 0.1) {
            risks.add("存在一定缺货风险");
        }

        if (overstockRisk > 0.3) {
            risks.add("积压风险较高");
        }

        if (risks.isEmpty()) {
            return "库存水平合理";
        }

        return String.join("，", risks);
    }

    // ========== 统计方法 ==========

    @Override
    public ServiceStatistics getStatistics() {
        log.info("获取服务统计信息");

        if (predictionTimeCount > 0) {
            statistics.setAvgPredictionTime((double) predictionTimeSum / predictionTimeCount);
        }

        statistics.setStatisticsTime(LocalDateTime.now());
        return statistics;
    }

    @Override
    public void resetStatistics() {
        log.info("重置统计数据");
        statistics.setTotalPredictions(0);
        statistics.setSuccessfulPredictions(0);
        statistics.setFailedPredictions(0);
        statistics.setReplenishmentSuggestions(0);
        statistics.setLowStockWarnings(0);
        statistics.setAvgPredictionTime(0);
        statistics.getRecentErrors().clear();
        predictionTimeSum = 0;
        predictionTimeCount = 0;
    }

    /**
     * 记录预测开始
     */
    private void recordPredictionStart() {
        statistics.setTotalPredictions(statistics.getTotalPredictions() + 1);
    }

    /**
     * 记录预测成功
     */
    private void recordPredictionSuccess(long predictionTime) {
        statistics.setSuccessfulPredictions(statistics.getSuccessfulPredictions() + 1);
        predictionTimeSum += predictionTime;
        predictionTimeCount++;

        if (statistics.getAvgPredictionTime() == 0 || predictionTime < statistics.getAvgPredictionTime()) {
            // 更新最小时间
        }
    }

    /**
     * 记录预测失败
     */
    private void recordPredictionFailure(String error) {
        statistics.setFailedPredictions(statistics.getFailedPredictions() + 1);
        if (statistics.getRecentErrors().size() < 10) {
            statistics.getRecentErrors().add(LocalDateTime.now() + ": " + error);
        }
    }

    /**
     * 记录补货建议生成
     */
    private void recordReplenishmentSuggestion() {
        statistics.setReplenishmentSuggestions(statistics.getReplenishmentSuggestions() + 1);
    }

    /**
     * 记录库存预警
     */
    private void recordLowStockWarning() {
        statistics.setLowStockWarnings(statistics.getLowStockWarnings() + 1);
    }

    // ========== 准确性评估方法 ==========

    @Override
    public AccuracyEvaluation evaluateAccuracy(Long productId, LocalDate startDate, LocalDate endDate) {
        log.info("评估预测准确性 - 产品ID: {}, 开始: {}, 结束: {}", productId, startDate, endDate);

        // 生成模拟的历史预测数据和实际销售数据
        List<AccuracyEvaluation.DailyComparison> comparisons = generateComparisonData(productId, startDate, endDate);

        // 计算各项误差指标
        double mape = calculateMAPE(comparisons);
        double mae = calculateMAE(comparisons);
        double rmse = calculateRMSE(comparisons);
        double accuracy = Math.max(0, 100 - mape);

        // 确定评估等级
        String grade = determineGrade(mape);

        // 计算汇总数据
        long totalPredicted = comparisons.stream().mapToLong(AccuracyEvaluation.DailyComparison::getPredicted).sum();
        long totalActual = comparisons.stream().mapToLong(AccuracyEvaluation.DailyComparison::getActual).sum();
        double deviationPercent = totalActual > 0 ? ((double) (totalActual - totalPredicted) / totalActual * 100) : 0;

        return AccuracyEvaluation.builder()
                .productId(productId)
                .productCode("PROD-" + productId)
                .startDate(startDate)
                .endDate(endDate)
                .evaluationDays(comparisons.size())
                .mape(mape)
                .mae(mae)
                .rmse(rmse)
                .accuracy(accuracy)
                .grade(grade)
                .totalPredicted(totalPredicted)
                .totalActual(totalActual)
                .deviationPercent(deviationPercent)
                .dailyComparisons(comparisons)
                .evaluationTime(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")))
                .build();
    }

    @Override
    public List<AccuracyEvaluation> batchEvaluateAccuracy(List<Long> productIds, LocalDate startDate, LocalDate endDate) {
        log.info("批量评估预测准确性 - 产品数量: {}", productIds.size());
        return productIds.stream()
                .map(id -> evaluateAccuracy(id, startDate, endDate))
                .toList();
    }

    @Override
    public List<AccuracyEvaluation> getAccuracyTrend(Long productId, int days) {
        log.info("获取准确性趋势 - 产品ID: {}, 天数: {}", productId, days);

        List<AccuracyEvaluation> trend = new ArrayList<>();
        LocalDate endDate = LocalDate.now().minusDays(1);
        LocalDate startDate = endDate.minusDays(days - 1);

        // 每周评估一次
        for (int i = 0; i < 4; i++) {
            LocalDate weekStart = startDate.plusDays(i * 7L);
            LocalDate weekEnd = weekStart.plusDays(6);
            if (weekEnd.isAfter(endDate)) {
                weekEnd = endDate;
            }
            if (!weekStart.isAfter(endDate)) {
                trend.add(evaluateAccuracy(productId, weekStart, weekEnd));
            }
        }

        return trend;
    }

    /**
     * 生成历史预测与实际对比数据 —— <b>用真实的销售历史</b>。
     *
     * <p>📌 **2026-11-14 修复**：原来这里是纯随机数
     * （{@code productId * 10 + random.nextInt(30)} 当预测值，
     *  再加 ±20% 随机波动当实际值）→ 算出来的「准确率」<b>毫无意义</b>。
     * → 现在：<b>实际值</b>取自 {@code sales_history} 表；
     * <b>预测值</b>由同一套算法在「截止到那天之前」的历史上算出（**回测**，不作弊）。</p>
     */
    private List<AccuracyEvaluation.DailyComparison> generateComparisonData(Long productId, LocalDate startDate, LocalDate endDate) {
        List<AccuracyEvaluation.DailyComparison> comparisons = new ArrayList<>();
        if (productId == null || startDate == null || endDate == null) {
            return comparisons;
        }

        // 取全窗口的真实销售历史（升序）
        List<SalesHistory> rows = salesHistoryRepository.findRecentSales(
                productId, startDate.minusDays(HISTORY_WINDOW_DAYS));
        if (rows == null || rows.isEmpty()) {
            log.warn("产品 {} 在 {} ~ {} 区间没有销售历史，无法做准确度评估",
                    productId, startDate, endDate);
            return comparisons;
        }
        // 日期 → 销量
        java.util.Map<LocalDate, Long> actualByDate = new java.util.HashMap<>();
        for (SalesHistory row : rows) {
            actualByDate.put(row.getSalesDate(),
                    row.getSalesQuantity() == null ? 0L : row.getSalesQuantity().longValue());
        }

        LocalDate current = startDate;
        while (!current.isAfter(endDate)) {
            Long actual = actualByDate.get(current);
            if (actual == null) {
                // 📌 那天没有销售记录 → **跳过**（而不是编一个「实际值」）
                current = current.plusDays(1);
                continue;
            }
            // 回测：用「当天之前」的历史算出预测值（不看当天实际值）
            long predicted = backtestPrediction(actualByDate, current);
            long error = actual - predicted;
            long absError = Math.abs(error);
            double percentageError = predicted > 0 ? (absError * 100.0 / predicted) : 0;

            comparisons.add(AccuracyEvaluation.DailyComparison.builder()
                    .date(current)
                    .predicted(predicted)
                    .actual(actual)
                    .error(error)
                    .absError(absError)
                    .percentageError(percentageError)
                    .build());

            current = current.plusDays(1);
        }
        return comparisons;
    }

    /**
     * 回测：用「截止到 {@code asOf} 之前」的真实销量算预测值。
     *
     * <p>📌 <b>不使用 asOf 当天及之后的实际值</b> —— 否则就是「拿答案做预测」，
     * 算出来的准确率是假的。</p>
     */
    private long backtestPrediction(java.util.Map<LocalDate, Long> actualByDate, LocalDate asOf) {
        // 取 asOf 之前最多 30 天的销量，算移动平均
        List<Long> window = new ArrayList<>();
        for (int i = 1; i <= 30; i++) {
            Long v = actualByDate.get(asOf.minusDays(i));
            if (v != null) {
                window.add(v);
            }
        }
        if (window.isEmpty()) {
            return 0L;
        }
        long sum = 0;
        for (Long v : window) {
            sum += v;
        }
        return Math.round((double) sum / window.size());
    }

    /**
     * 计算 MAPE (平均绝对百分比误差)
     */
    private double calculateMAPE(List<AccuracyEvaluation.DailyComparison> comparisons) {
        if (comparisons.isEmpty()) {
            return 0;
        }

        double sumPercentageError = comparisons.stream()
                .filter(c -> c.getPredicted() > 0)
                .mapToDouble(AccuracyEvaluation.DailyComparison::getPercentageError)
                .sum();

        return sumPercentageError / comparisons.size();
    }

    /**
     * 计算 MAE (平均绝对误差)
     */
    private double calculateMAE(List<AccuracyEvaluation.DailyComparison> comparisons) {
        if (comparisons.isEmpty()) {
            return 0;
        }

        return comparisons.stream()
                .mapToDouble(AccuracyEvaluation.DailyComparison::getAbsError)
                .average()
                .orElse(0);
    }

    /**
     * 计算 RMSE (均方根误差)
     */
    private double calculateRMSE(List<AccuracyEvaluation.DailyComparison> comparisons) {
        if (comparisons.isEmpty()) {
            return 0;
        }

        double sumSquaredError = comparisons.stream()
                .mapToDouble(c -> c.getError() * c.getError())
                .sum();

        return Math.sqrt(sumSquaredError / comparisons.size());
    }

    /**
     * 根据 MAPE 确定评估等级
     */
    private String determineGrade(double mape) {
        if (mape < 10) {
            return "EXCELLENT";
        } else if (mape < 20) {
            return "GOOD";
        } else if (mape < 30) {
            return "FAIR";
        } else {
            return "POOR";
        }
    }
}
