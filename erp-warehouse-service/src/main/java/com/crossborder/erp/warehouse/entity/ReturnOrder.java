package com.crossborder.erp.warehouse.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 退货单（销售退货 / 采购退货）
 *
 * <p>补齐 issue #12 清单 2 指出的缺口 —— 改之前
 * {@link com.crossborder.erp.warehouse.enums.InboundType#RETURN} /
 * {@link com.crossborder.erp.warehouse.enums.OutboundType#RETURN}
 * 只是<b>两个枚举值</b>，没有任何退货单实体：退货这件事在库里不存在，
 * 只能靠手工建一张普通出入库单顶着，而退货特有的信息
 * （退款金额 / 原单号 / 退货原因 / 审核人 / 商品状况）一个都存不下。</p>
 *
 * <p><b>为什么独立成表而不是给 wms_inbound_order 加列</b>：
 * 出入库单是<b>库存动作</b>的凭证（货动了），退货单是<b>业务单据</b>（钱要退）。
 * 一张退货单会<b>生成</b>一张出入库单（采购退货 → 退货出库；销售退货 → 退货入库），
 * 两者是上下游关系，不是同一件事。混在一张表里，退货特有的字段
 * 对 95% 的普通出入库单都是空的。</p>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Data
@TableName("wms_return_order")
public class ReturnOrder {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 退货单号 */
    private String returnNo;

    /** 退货类型，对应 {@link com.crossborder.erp.warehouse.enums.ReturnType} */
    private String returnType;

    /** 仓库 ID */
    private Long warehouseId;

    /** 往来单位类型：CUSTOMER / SUPPLIER */
    private String partnerType;

    private Long partnerId;

    private String partnerName;

    /** 原订单号（退的是哪一单的货） */
    private String originalOrderNo;

    /** 原出库单号（销售退货） */
    private String originalOutboundNo;

    /** 原入库单号（采购退货） */
    private String originalInboundNo;

    /** 生成的入库单 ID（销售退货：货退回仓库） */
    private Long generatedInboundId;

    /** 生成的出库单 ID（采购退货：货退给供应商） */
    private Long generatedOutboundId;

    /** 退货原因 */
    private String returnReason;

    /** 退货总数量 */
    private Integer totalQuantity;

    /** 应退 / 应收金额 */
    private BigDecimal refundAmount;

    /** 已退 / 已收金额 */
    private BigDecimal refundedAmount;

    /** 状态，对应 {@link com.crossborder.erp.warehouse.enums.ReturnStatus} */
    private String status;

    private String approvedBy;

    private LocalDateTime approvedTime;

    private String rejectReason;

    private LocalDateTime completedTime;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
