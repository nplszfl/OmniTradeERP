package com.crossborder.erp.finance.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 应收应付核销记录视图对象
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Data
public class ArpSettlementVO {

    private Long id;

    private String settlementNo;

    private Long billId;

    /** 核销类型（小写）：payment / writeoff */
    private String settlementType;

    /** 核销类型中文说明 */
    private String settlementTypeLabel;

    /** 资金账户 ID（坏账核销为 null） */
    private Long accountId;

    /** 关联财务流水 ID（坏账核销为 null） */
    private Long recordId;

    private BigDecimal amount;

    private LocalDateTime settleTime;

    private String reason;

    private String remark;

    private LocalDateTime createTime;
}
