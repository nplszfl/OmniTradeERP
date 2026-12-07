package com.crossborder.inventoryprediction.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 库存周转率视图（对齐前端 + 对齐表结构）
 *
 * <p>📌 **2026-12-03 新增**：把 {@code inventory_turnover} 表的行
 * 以**不泄漏实体**的形状暴露给前端。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryTurnoverVO {

    /** 记录ID */
    private Long id;

    /** 产品ID */
    private Long productId;

    /** 计算周期（天） */
    private Integer calculationPeriodDays;

    /** 周转率 */
    private BigDecimal turnoverRate;

    /** 平均库存 */
    private BigDecimal avgInventory;

    /** 总销量 */
    private Long totalSalesQuantity;

    /** 总销售额 */
    private BigDecimal totalSalesAmount;

    /** 库存天数（可售天数） */
    private Integer inventoryDays;

    /** 统计开始日期 */
    private LocalDate startDate;

    /** 统计结束日期 */
    private LocalDate endDate;

    /** 落库时间 */
    private LocalDateTime createTime;
}
