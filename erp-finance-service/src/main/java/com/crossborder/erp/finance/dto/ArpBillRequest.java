package com.crossborder.erp.finance.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 应收应付单据创建请求
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Data
public class ArpBillRequest {

    /** 方向：RECEIVABLE 应收 / PAYABLE 应付（大小写均可） */
    private String direction;

    /** 往来单位类型：CUSTOMER / SUPPLIER */
    private String partnerType;

    /** 往来单位 ID */
    private Long partnerId;

    /** 往来单位名称 */
    private String partnerName;

    /** 关联订单号 */
    private String orderNo;

    /** 币种，缺省 USD */
    private String currency;

    /** 单据总金额 */
    private BigDecimal totalAmount;

    /** 到期日 */
    private LocalDate dueDate;

    /** 备注 */
    private String remark;
}
