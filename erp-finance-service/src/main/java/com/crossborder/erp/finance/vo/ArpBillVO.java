package com.crossborder.erp.finance.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 应收应付单据视图对象
 *
 * <p>字段名与前端契约 {@code erp-web/src/api/finance.ts} 的 {@code ArpBill} 保持一致。</p>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Data
public class ArpBillVO {

    private Long id;

    /** 单据号 */
    private String billNo;

    /** 方向（小写，前端直接当标签用）：receivable / payable */
    private String direction;

    /** 方向中文说明 */
    private String directionLabel;

    /** 往来单位类型（小写）：customer / supplier */
    private String partnerType;

    private Long partnerId;

    private String partnerName;

    private String orderNo;

    private String currency;

    private BigDecimal totalAmount;

    private BigDecimal settledAmount;

    private BigDecimal writtenOffAmount;

    private BigDecimal balance;

    private LocalDate dueDate;

    /** 状态（小写）：open / partial / settled / written_off */
    private String status;

    /** 状态中文说明 */
    private String statusLabel;

    /** 是否已逾期（到期日已过且仍有未结余额） */
    private Boolean overdue;

    /** 逾期天数（未逾期为 0） */
    private Integer overdueDays;

    private String remark;

    private LocalDateTime createTime;
}
