package com.crossborder.inventoryprediction.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 库存周转率（对应 {@code erp_inventory_prediction_db.inventory_turnover} 表）
 *
 * <p>📌 **2026-12-03 新增**：这张表**从建库起就存在**（还带
 * {@code idx_product_id} / {@code idx_start_end_dates} 两个索引，
 * 字段也齐���：周转率 / 平均库存 / 总销量 / 总销售额 / 库存天数 / 起止日期），
 * 但**整个模块没有对应实体、没有 Repository、没有写路径** →
 * <b>表永远是空的</b>。</p>
 *
 * <p>📌 **为什么这个缺陷特别隐蔽**：库存预测服务的
 * {@code GET /api/v1/inventory-prediction/turnover} 接口<b>看上去完全正常</b>
 * —— 它会实时算一个周转率返回给前端（{@code TurnoverVO}），
 * 页面也照样渲染数字。<b>但那个数字只活在一次 HTTP 响应里</b>：
 * 没有历史留存、没有趋势、没有对比、关掉页面就没了。
 * → 「功能看起来在，数据其实从没产生过」（规则 126 的同款病灶）。</p>
 *
 * <p>📌 **类名不带 {@code Entity} 后缀**：模块里已有一个 DTO 叫
 * {@code com.crossborder.inventoryprediction.dto.ReplenishmentSuggestion}
 * （同名会冲突），而本类名 {@code InventoryTurnover} 本身不冲突 → 直接用表名。</p>
 *
 * <p>📌 **表名没有 {@code t_} 前缀**：本模块的活表（{@code inventory} /
 * {@code sales_history} / {@code sales_prediction} / {@code replenishment_suggestion} /
 * {@code prediction_task}）**一律无前缀** → 与模块内既有约定保持一致。</p>
 */
@Entity
@Table(name = "inventory_turnover",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_product_period",
                columnNames = {"product_id", "start_date", "end_date"}),
        indexes = {
                @Index(name = "idx_product_id", columnList = "product_id"),
                @Index(name = "idx_start_end_dates", columnList = "start_date, end_date")
        })
public class InventoryTurnover {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 产品ID */
    @Column(name = "product_id", nullable = false)
    private Long productId;

    /** 计算周期（天） */
    @Column(name = "calculation_period_days", nullable = false)
    private Integer calculationPeriodDays = 0;

    /** 周转率（销售数量 / 平均库存） */
    @Column(name = "turnover_rate", nullable = false)
    private BigDecimal turnoverRate = BigDecimal.ZERO;

    /** 平均库存 */
    @Column(name = "avg_inventory")
    private BigDecimal avgInventory;

    /** 总销量 */
    @Column(name = "total_sales_quantity")
    private Long totalSalesQuantity;

    /** 总销售额 */
    @Column(name = "total_sales_amount")
    private BigDecimal totalSalesAmount;

    /** 库存天数（可售天数） */
    @Column(name = "inventory_days")
    private Integer inventoryDays;

    /** 统计开始日期 */
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** 统计结束日期 */
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /** 创建时间 */
    @Column(name = "create_time")
    private LocalDateTime createTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getProductId() {
        return productId;
    }

    public void setProductId(Long productId) {
        this.productId = productId;
    }

    public Integer getCalculationPeriodDays() {
        return calculationPeriodDays;
    }

    public void setCalculationPeriodDays(Integer calculationPeriodDays) {
        this.calculationPeriodDays = calculationPeriodDays;
    }

    public BigDecimal getTurnoverRate() {
        return turnoverRate;
    }

    public void setTurnoverRate(BigDecimal turnoverRate) {
        this.turnoverRate = turnoverRate;
    }

    public BigDecimal getAvgInventory() {
        return avgInventory;
    }

    public void setAvgInventory(BigDecimal avgInventory) {
        this.avgInventory = avgInventory;
    }

    public Long getTotalSalesQuantity() {
        return totalSalesQuantity;
    }

    public void setTotalSalesQuantity(Long totalSalesQuantity) {
        this.totalSalesQuantity = totalSalesQuantity;
    }

    public BigDecimal getTotalSalesAmount() {
        return totalSalesAmount;
    }

    public void setTotalSalesAmount(BigDecimal totalSalesAmount) {
        this.totalSalesAmount = totalSalesAmount;
    }

    public Integer getInventoryDays() {
        return inventoryDays;
    }

    public void setInventoryDays(Integer inventoryDays) {
        this.inventoryDays = inventoryDays;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }
}
