package com.crossborder.erp.warehouse.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.crossborder.erp.warehouse.entity.ReturnDetail;
import com.crossborder.erp.warehouse.entity.ReturnOrder;

import java.math.BigDecimal;
import java.util.List;

/**
 * 退货服务接口（销售退货 / 采购退货）
 *
 * <p>补齐 issue #12 清单 2 指出的缺口 —— 改之前
 * {@code InboundType.RETURN} / {@code OutboundType.RETURN} 只是两个枚举值，
 * 没有任何退货单实体：退货这件事在库里不存在。</p>
 *
 * <p><b>状态机</b>（刻意与出入库单的 0/1/-1 分开 —— 退货多了「审核」和「退款」两个环节）：</p>
 * <pre>
 * APPLIED ──approve──▶ APPROVED ──receive/ship──▶ RECEIVED / SHIPPED ──complete──▶ COMPLETED
 *    │                     │
 *    └──cancel──▶ CANCELLED   └──reject──▶ REJECTED
 * </pre>
 *
 * <p>📌 <b>为什么 RECEIVED / SHIPPED 不能直接等于 COMPLETED</b>：
 * 货收回来了 ≠ 钱退完了。退款是独立的一步（可能分批退、可能走财务的应收应付单），
 * 合成一个状态就再也查不出「哪些退货收了货但还没退钱」——
 * 而这正是财务最需要盯的清单。</p>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
public interface ReturnService {

    // ==================== 创建与查询 ====================

    /**
     * 创建退货单（状态 APPLIED，待审核）
     *
     * @param order   退货单主表
     * @param details 退货明细
     * @return 退货单 ID
     */
    Long createReturnOrder(ReturnOrder order, List<ReturnDetail> details);

    /**
     * 按 ID 查退货单
     */
    ReturnOrder getReturnOrder(Long returnOrderId);

    /**
     * 分页查退货单
     *
     * @param warehouseId 仓库 ID（可空 = 全部）
     * @param returnType  退货类型（可空 = 全部）
     * @param status      状态（可空 = 全部）
     */
    Page<ReturnOrder> listReturnOrders(Long warehouseId, String returnType, String status,
                                       int page, int size);

    /**
     * 查退货明细
     */
    List<ReturnDetail> getReturnDetails(Long returnOrderId);

    // ==================== 状态流转 ====================

    /**
     * 审核通过
     *
     * @param returnOrderId 退货单 ID
     * @param approver      审核人
     */
    void approveReturnOrder(Long returnOrderId, String approver);

    /**
     * 审核驳回（终态，不可再流转）
     *
     * @param returnOrderId 退货单 ID
     * @param approver      审核人
     * @param rejectReason  驳回原因（必填）
     */
    void rejectReturnOrder(Long returnOrderId, String approver, String rejectReason);

    /**
     * 收发货：生成对应的出入库单并真正动库存
     *
     * <p>销售退货 → 生成<b>入库单</b>（货退回仓库，库存增加）；<br>
     * 采购退货 → 生成<b>出库单</b>（货退给供应商，库存减少）。</p>
     *
     * <p>📌 <b>这一步是整个退货流程里唯一真正动库存的地方</b> ——
     * 审核通过时库存还不动（货还没收到/还没发出）。</p>
     *
     * @param returnOrderId 退货单 ID
     * @return 生成的出入库单 ID
     */
    Long receiveOrShipReturn(Long returnOrderId);

    /**
     * 登记退款（可分多次）
     *
     * @param returnOrderId 退货单 ID
     * @param amount        本次退款金额
     * @param remark        备注
     */
    void recordRefund(Long returnOrderId, BigDecimal amount, String remark);

    /**
     * 完成退货（要求已收发货 + 款项已结清）
     */
    void completeReturnOrder(Long returnOrderId);

    /**
     * 取消退货单（仅 APPLIED / APPROVED 状态可取消，已收发货的不能取消）
     *
     * @param returnOrderId 退货单 ID
     * @param reason        取消原因
     */
    void cancelReturnOrder(Long returnOrderId, String reason);
}
