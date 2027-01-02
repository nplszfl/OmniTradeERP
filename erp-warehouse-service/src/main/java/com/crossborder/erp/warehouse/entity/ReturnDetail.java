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
 * 退货明细
 *
 * <p><b>{@code originalQuantity} 是防「退的比买的多」的关键列</b> ——
 * 与 {@code quantity} 比对就能发现异常，拦在审核之前
 * （已审核之后才发现就要走退款冲正，更麻烦）。</p>
 *
 * <p><b>{@code itemCondition} 决定这批货能不能重新上架</b> ——
 * 没这一列，退回来的坏货会和好货混进同一个库位，
 * 拣货员拿到才发现是坏的，而那时订单已经发出去了。</p>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Data
@TableName("wms_return_detail")
public class ReturnDetail {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 退货单 ID */
    private Long returnOrderId;

    private Long productId;

    private String skuCode;

    private String productName;

    /** 退货数量 */
    private Integer quantity;

    /** 原单数量（用于校验退货数量不超原单） */
    private Integer originalQuantity;

    /** 单价 */
    private BigDecimal unitPrice;

    /** 应退金额 */
    private BigDecimal refundAmount;

    private String locationCode;

    private String batchNo;

    /** 商品状况，对应 {@link com.crossborder.erp.warehouse.enums.ItemCondition} */
    private String itemCondition;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
