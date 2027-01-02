package com.crossborder.erp.finance.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 往来对账结果
 *
 * <p><b>为什么不叫「对得上/对不上」而要给出三个金额</b>：
 * 应收应付的对账口径是「单据侧」与「核销侧」两条链互相独立 ——
 * 单据表里 {@code totalAmount - settledAmount - writtenOffAmount} 应该恒等于 {@code balance}，
 * 而核销表里 {@code SUM(amount)} 应该恒等于 {@code settledAmount + writtenOffAmount}。
 * 只报一个「是否一致」，排查时无从下手；给出三个分量才能定位是单据被改脏了还是核销漏了一笔。</p>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Data
public class ArpReconciliationVO {

    /** 往来单位类型 */
    private String partnerType;

    /** 往来单位 ID */
    private Long partnerId;

    /** 往来单位名称 */
    private String partnerName;

    /** 对账区间起（含） */
    private LocalDate startDate;

    /** 对账区间止（含） */
    private LocalDate endDate;

    /** 单据总金额合计 */
    private BigDecimal billTotal;

    /** 单据已核销金额合计（settled + writtenOff） */
    private BigDecimal billSettled;

    /** 单据坏账核销合计 */
    private BigDecimal billWrittenOff;

    /** 单据剩余未结合计 */
    private BigDecimal billBalance;

    /** 核销表实收实付合计（PAYMENT） */
    private BigDecimal paymentTotal;

    /** 核销表坏账核销合计（WRITEOFF） */
    private BigDecimal writeoffTotal;

    /** 核销表合计（paymentTotal + writeoffTotal） */
    private BigDecimal settlementTotal;

    /** 差额 = billSettled - settlementTotal（0 = 一致） */
    private BigDecimal difference;

    /** 是否一致 */
    private Boolean matched;

    /** 不一致的明细说明（一致时为空） */
    private List<String> errors;

    /** 参与对账的单据数 */
    private Integer billCount;

    /** 参与对账的核销记录数 */
    private Integer settlementCount;
}
