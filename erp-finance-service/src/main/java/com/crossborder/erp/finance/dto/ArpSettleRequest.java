package com.crossborder.erp.finance.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 应收应付核销请求
 *
 * <p>收付款核销（{@code PAYMENT}）必须传 {@code accountId} —— 真金白银要动账户余额；
 * 坏账核销（{@code WRITEOFF}）必须传 {@code reason} —— 没有资金流动，但要有审计依据。</p>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Data
public class ArpSettleRequest {

    /** 核销类型：PAYMENT 收付款 / WRITEOFF 坏账核销 */
    private String settlementType;

    /** 资金账户 ID（收付款核销必填） */
    private Long accountId;

    /** 分类 ID（收付款核销可选，指定流水归到哪个财务分类） */
    private Long categoryId;

    /** 核销金额 */
    private BigDecimal amount;

    /** 核销时间，缺省取当前时间 */
    private LocalDateTime settleTime;

    /** 核销原因（坏账核销必填） */
    private String reason;

    /** 备注 */
    private String remark;
}
