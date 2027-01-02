package com.crossborder.erp.finance.dto;

import com.crossborder.erp.finance.enums.ArpBillStatus;
import com.crossborder.erp.finance.enums.ArpDirection;
import com.crossborder.erp.finance.enums.ArpPartnerType;
import lombok.Data;

import java.time.LocalDate;

/**
 * 应收应付单据查询 DTO
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Data
public class ArpBillQuery {

    /** 方向 */
    private ArpDirection direction;

    /** 往来单位类型 */
    private ArpPartnerType partnerType;

    /** 往来单位 ID */
    private Long partnerId;

    /** 状态 */
    private ArpBillStatus status;

    /** 到期日下界 */
    private LocalDate dueDateFrom;

    /** 到期日上界 */
    private LocalDate dueDateTo;

    /** 只看已逾期（dueDate < today 且未结清） */
    private Boolean overdueOnly;

    /** 关键词：匹配单据号 / 订单号 / 往来单位名称 */
    private String keyword;

    /** 页码，从 1 开始 */
    private Integer page = 1;

    /** 每页条数 */
    private Integer size = 20;
}
