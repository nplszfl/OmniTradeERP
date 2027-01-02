package com.crossborder.erp.finance.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.crossborder.erp.finance.enums.ArpSettlementType;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 应收应付核销记录
 *
 * <p><b>{@code accountId} / {@code recordId} 允许为 null —— 这是坏账核销与收付款核销的
 * 本质区别</b>：</p>
 * <ul>
 *   <li>{@link ArpSettlementType#PAYMENT} 真金白银动了 → 必须落一条 {@code fin_record} 流水、
 *       改 {@code fin_account.balance}，所以这两列有值；</li>
 *   <li>{@link ArpSettlementType#WRITEOFF} <b>没有资金流动</b> → 不产生流水、不动余额，两列留空。</li>
 * </ul>
 *
 * <p>⚠️ 若把坏账核销也写成一条流水，账户余额会被凭空改掉 → 往来对账必然对不上。</p>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Data
@TableName("fin_arp_settlement")
public class ArpSettlement {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 核销单号 */
    private String settlementNo;

    /** 关联应收应付单 ID */
    private Long billId;

    /** 核销类型：PAYMENT 收付款 / WRITEOFF 坏账核销 */
    private ArpSettlementType settlementType;

    /** 资金账户 ID（坏账核销为 null） */
    private Long accountId;

    /** 关联财务流水 ID（坏账核销为 null） */
    private Long recordId;

    /** 核销金额 */
    private BigDecimal amount;

    /** 核销时间 */
    private LocalDateTime settleTime;

    /** 核销原因（坏账核销必填） */
    private String reason;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    @TableField(select = false)
    private Integer deleted;
}
