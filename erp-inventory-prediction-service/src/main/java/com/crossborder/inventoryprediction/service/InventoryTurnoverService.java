package com.crossborder.inventoryprediction.service;

import com.crossborder.inventoryprediction.dto.InventoryTurnoverVO;

import java.util.List;

/**
 * 库存周转率服务（写路径 + 历史查询）
 *
 * <p>📌 **2026-12-03 新增**：{@code inventory_turnover} 表**从建库起就存在**
 * （字段齐全：周转率 / 平均库存 / 总销量 / 总销售额 / 库存天数 / 起止日期），
 * 但**整个模块没有实体、没有 Repository、没有写路径** →
 * <b>表永远是空的</b> → 任何读它的报表/趋势图恒为空白，
 * 而 {@code GET /api/v1/inventory-prediction/turnover} 接口
 * **看上去完全正常**（它实时算一个数返回）→ 「功能看起来在，数据从没产生过」。</p>
 *
 * <p>📌 **本服务只做两件事**：</p>
 * <ol>
 *   <li>把真实销量 / 真实库存算出的周转率<b>写进</b> {@code inventory_turnover}
 *       （同产品同区间唯一 → 重跑是<b>更新</b>而不是插一堆重复行）；</li>
 *   <li>把已落库的周转率<b>读出来</b>（历史趋势），而不是每次都实时重算。</li>
 * </ol>
 *
 * <p>📌 **不编数字**：没有销售历史 → <b>不写行</b>（规则 43/56）——
 * 「预测这个产品卖 0 件」和「**没数据**」是两回事，写进表里会让读表的人误判。</p>
 */
public interface InventoryTurnoverService {

    /**
     * 跑一轮周转率计算并落库。
     *
     * @param periodDays 统计周期（天）
     * @return 结果摘要（受监控产品数 / 写入行数 / 无历史产品数 / 跳过原因）
     */
    TurnoverRoundResult calculateAndPersistTurnover(int periodDays);

    /**
     * 查某产品已落库的周转率历史（按区间结束日期倒序）。
     *
     * @param productId 产品ID
     * @param limit 最多返回多少条
     */
    List<InventoryTurnoverVO> getTurnoverHistory(Long productId, int limit);

    /**
     * 一轮周转率计算的结果摘要。
     *
     * <p>📌 为什么是**独立类型**而不是裸 {@code Map}：
     * 裸 Map 的 key 全靠调用方记字符串 → 拼错就静默拿到 null。
     * 这里给成具名类型 → 编译期就锁住。</p>
     */
    class TurnoverRoundResult {

        /** 本轮纳入计算的产品数（真查库存表，不是写死的 ID 列表） */
        private int monitoredProducts;

        /** 实际写入 {@code inventory_turnover} 的行数 */
        private int turnoverRows;

        /** 没有销售历史、因此**没有写行**的产品数 */
        private int productsWithoutHistory;

        /** 统计周期（天） */
        private int periodDays;

        /** 没有可计算对象时的原因（null = 正常计算过） */
        private String skippedReason;

        public int getMonitoredProducts() {
            return monitoredProducts;
        }

        public void setMonitoredProducts(int monitoredProducts) {
            this.monitoredProducts = monitoredProducts;
        }

        public int getTurnoverRows() {
            return turnoverRows;
        }

        public void setTurnoverRows(int turnoverRows) {
            this.turnoverRows = turnoverRows;
        }

        public int getProductsWithoutHistory() {
            return productsWithoutHistory;
        }

        public void setProductsWithoutHistory(int productsWithoutHistory) {
            this.productsWithoutHistory = productsWithoutHistory;
        }

        public int getPeriodDays() {
            return periodDays;
        }

        public void setPeriodDays(int periodDays) {
            this.periodDays = periodDays;
        }

        public String getSkippedReason() {
            return skippedReason;
        }

        public void setSkippedReason(String skippedReason) {
            this.skippedReason = skippedReason;
        }
    }
}
