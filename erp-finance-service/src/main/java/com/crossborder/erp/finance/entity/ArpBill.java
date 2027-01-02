package com.crossborder.erp.finance.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.crossborder.erp.finance.enums.ArpBillStatus;
import com.crossborder.erp.finance.enums.ArpDirection;
import com.crossborder.erp.finance.enums.ArpPartnerType;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 应收应付单据
 *
 * <p>补齐 issue #12 清单 4 指出的缺口 —— 改之前本模块只有 {@code fin_record}（钱进/钱出的
 * <b>流水</b>），而「客户欠我多少、我欠供应商多少、收了多少、还剩多少」在库里根本不存在：
 * {@code FinanceType} 只有 INCOME / EXPENSE / REFUND 三个值，全仓 grep 不到
 * Receivable / Payable / BadDebt / writeOff 任何实现。</p>
 *
 * <p><b>建模要点</b>：单据与核销分两张表 —— 一个应收单可以分多次收款
 * （先收 30%，发货后再收 70%），也可以部分收、部分坏账核销 → 一对多。
 * {@code balance = totalAmount - settledAmount - writtenOffAmount} 由服务层维护，
 * DDL 只存三个分量，避免「存了又能被算错」。</p>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Data
@TableName("fin_arp_bill")
public class ArpBill {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 单据号 */
    private String billNo;

    /** 方向：RECEIVABLE 应收 / PAYABLE 应付 */
    private ArpDirection direction;

    /** 往来单位类型：CUSTOMER 客户 / SUPPLIER 供应商 */
    private ArpPartnerType partnerType;

    /** 往来单位 ID */
    private Long partnerId;

    /** 往来单位名称（冗余快照，往来对账报表直接用，不依赖跨服务联查） */
    private String partnerName;

    /** 关联订单号 */
    private String orderNo;

    /** 币种 */
    private String currency;

    /** 单据总金额 */
    private BigDecimal totalAmount;

    /** 已收 / 已付金额 */
    private BigDecimal settledAmount;

    /** 已坏账核销金额 */
    private BigDecimal writtenOffAmount;

    /** 剩余未结金额 */
    private BigDecimal balance;

    /** 到期日 */
    private LocalDate dueDate;

    /** 状态 */
    private ArpBillStatus status;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    @TableField(select = false)
    private Integer deleted;
}
