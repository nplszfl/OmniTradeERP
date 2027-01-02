package com.crossborder.erp.warehouse.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.crossborder.erp.common.exception.BusinessException;
import com.crossborder.erp.warehouse.entity.InboundDetail;
import com.crossborder.erp.warehouse.entity.InboundOrder;
import com.crossborder.erp.warehouse.entity.OutboundDetail;
import com.crossborder.erp.warehouse.entity.OutboundOrder;
import com.crossborder.erp.warehouse.entity.ReturnDetail;
import com.crossborder.erp.warehouse.entity.ReturnOrder;
import com.crossborder.erp.warehouse.enums.InboundType;
import com.crossborder.erp.warehouse.enums.ItemCondition;
import com.crossborder.erp.warehouse.enums.OutboundType;
import com.crossborder.erp.warehouse.enums.ReturnPartnerType;
import com.crossborder.erp.warehouse.enums.ReturnStatus;
import com.crossborder.erp.warehouse.enums.ReturnType;
import com.crossborder.erp.warehouse.mapper.ReturnDetailMapper;
import com.crossborder.erp.warehouse.mapper.ReturnOrderMapper;
import com.crossborder.erp.warehouse.service.ReturnService;
import com.crossborder.erp.warehouse.service.WarehouseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * 退货服务实现
 *
 * <p>补齐 issue #12 清单 2 的缺口：采购退货 / 销售退货的<b>独立业务流程</b>。</p>
 *
 * <p><b>本实现刻意守住的三条不变量</b>：</p>
 * <ol>
 *   <li><b>退货数量不许超过原单数量</b> —— 否则会出现「退的比买的多」，
 *       库里的货凭空变多，财务那边退款金额也对不上。</li>
 *   <li><b>审核通过不动库存，只有收发货才动</b> —— 审核只是「同意退货」，
 *       货还没收到/还没发出。这一条如果提前动库存，
 *       客户说一句「我要退货」库存就变了，会连带影响可售量。</li>
 *   <li><b>收发货必须生成真正的出入库单</b> —— 复用 {@code createInboundOrder} /
 *       {@code createOutboundOrder} 而不是自己改库位表，
 *       这样退货的库存动作会留下凭证、能在出入库报表里查到。</li>
 * </ol>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReturnServiceImpl implements ReturnService {

    private final ReturnOrderMapper returnOrderMapper;
    private final ReturnDetailMapper returnDetailMapper;
    private final WarehouseService warehouseService;

    // ==================== 创建与查询 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReturnOrder(ReturnOrder order, List<ReturnDetail> details) {
        if (order == null) {
            throw new BusinessException("退货单不能为空");
        }
        if (details == null || details.isEmpty()) {
            // 📌 退货单不允许空明细 —— 空明细意味着「不知道退什么」，
            //    而后面要按明细生成出入库单；空单会一路走到 COMPLETED 却什么都没退。
            throw new BusinessException("退货明细不能为空");
        }
        if (order.getWarehouseId() == null) {
            throw new BusinessException("退货仓库不能为空");
        }

        order.setReturnType(normalizeReturnType(order.getReturnType()));
        order.setPartnerType(normalizePartnerType(order.getPartnerType(), order.getReturnType()));

        if (order.getPartnerName() == null || order.getPartnerName().isBlank()) {
            throw new BusinessException("往来单位名称不能为空");
        }
        if (order.getReturnReason() == null || order.getReturnReason().isBlank()) {
            throw new BusinessException("退货原因不能为空");
        }

        // 📌 逐行校验 + 汇总，金额一律由服务层算，不接受调用方传入的合计
        int totalQty = 0;
        BigDecimal totalRefund = BigDecimal.ZERO.setScale(2);
        for (ReturnDetail detail : details) {
            validateDetail(detail);
            detail.setItemCondition(normalizeItemCondition(detail.getItemCondition()));

            // 📌 明细金额由服务层算：quantity × unitPrice。
            //    接受调用方传入的 refundAmount 会让「明细金额之和 ≠ 单据总金额」
            //    这种错一路带到退款环节，而退款金额只按单据总额退 → 差额永远查不出来。
            BigDecimal lineAmount = detail.getUnitPrice()
                    .multiply(BigDecimal.valueOf(detail.getQuantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            detail.setRefundAmount(lineAmount);

            totalQty += detail.getQuantity();
            totalRefund = totalRefund.add(lineAmount);
        }

        order.setReturnNo(generateReturnNo());
        order.setTotalQuantity(totalQty);
        order.setRefundAmount(totalRefund);
        order.setRefundedAmount(BigDecimal.ZERO.setScale(2));
        order.setStatus(ReturnStatus.APPLIED.getCode());
        order.setCreateTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());

        returnOrderMapper.insert(order);

        for (ReturnDetail detail : details) {
            detail.setReturnOrderId(order.getId());
            detail.setCreateTime(LocalDateTime.now());
            detail.setUpdateTime(LocalDateTime.now());
            returnDetailMapper.insert(detail);
        }

        log.info("创建退货单成功: {} {} {}", order.getReturnNo(),
                ReturnType.getDescription(order.getReturnType()), totalRefund.toPlainString());
        return order.getId();
    }

    @Override
    public ReturnOrder getReturnOrder(Long returnOrderId) {
        return returnOrderMapper.selectById(returnOrderId);
    }

    @Override
    public Page<ReturnOrder> listReturnOrders(Long warehouseId, String returnType, String status,
                                              int page, int size) {
        Page<ReturnOrder> pageObj = new Page<>(page, size);
        LambdaQueryWrapper<ReturnOrder> wrapper = new LambdaQueryWrapper<>();
        if (warehouseId != null) {
            wrapper.eq(ReturnOrder::getWarehouseId, warehouseId);
        }
        if (returnType != null && !returnType.isBlank()) {
            wrapper.eq(ReturnOrder::getReturnType, normalizeReturnType(returnType));
        }
        if (status != null && !status.isBlank()) {
            wrapper.eq(ReturnOrder::getStatus, normalizeStatus(status));
        }
        wrapper.orderByDesc(ReturnOrder::getCreateTime);
        return returnOrderMapper.selectPage(pageObj, wrapper);
    }

    @Override
    public List<ReturnDetail> getReturnDetails(Long returnOrderId) {
        LambdaQueryWrapper<ReturnDetail> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ReturnDetail::getReturnOrderId, returnOrderId);
        return returnDetailMapper.selectList(wrapper);
    }

    // ==================== 状态流转 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveReturnOrder(Long returnOrderId, String approver) {
        ReturnOrder order = requireOrder(returnOrderId);
        requireStatus(order, ReturnStatus.APPLIED, "只有已申请的退货单可以审核");

        if (approver == null || approver.isBlank()) {
            throw new BusinessException("审核人不能为空");
        }

        order.setStatus(ReturnStatus.APPROVED.getCode());
        order.setApprovedBy(approver);
        order.setApprovedTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        returnOrderMapper.updateById(order);

        log.info("退货单审核通过: {} 审核人={}", order.getReturnNo(), approver);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectReturnOrder(Long returnOrderId, String approver, String rejectReason) {
        ReturnOrder order = requireOrder(returnOrderId);
        requireStatus(order, ReturnStatus.APPLIED, "只有已申请的退货单可以驳回");

        if (rejectReason == null || rejectReason.isBlank()) {
            throw new BusinessException("驳回原因不能为空");
        }

        order.setStatus(ReturnStatus.REJECTED.getCode());
        order.setApprovedBy(approver);
        order.setApprovedTime(LocalDateTime.now());
        order.setRejectReason(rejectReason);
        order.setUpdateTime(LocalDateTime.now());
        returnOrderMapper.updateById(order);

        log.info("退货单已驳回: {} 原因={}", order.getReturnNo(), rejectReason);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long receiveOrShipReturn(Long returnOrderId) {
        ReturnOrder order = requireOrder(returnOrderId);
        requireStatus(order, ReturnStatus.APPROVED, "只有已审核的退货单可以收发货");

        List<ReturnDetail> details = getReturnDetails(returnOrderId);
        if (details.isEmpty()) {
            throw new BusinessException("退货单没有明细，无法收发货");
        }

        // 📌 **这一段是整个退货流程里唯一真正动库存的地方**。
        //    审核通过时库存还没动 —— 审核只是「同意退货」，
        //    货还没收到/还没发出。提前动库存会让「客户说一句要退货」
        //    就把可售量改掉。
        if (ReturnType.SALES.getCode().equals(order.getReturnType())) {
            // 销售退货：客户把货退回来 → 仓库收货 → 生成入库单
            InboundOrder inbound = new InboundOrder();
            inbound.setWarehouseId(order.getWarehouseId());
            inbound.setInboundType(InboundType.RETURN.getCode());
            inbound.setSupplierCode(order.getPartnerName());
            inbound.setSupplierName(order.getPartnerName());
            inbound.setExpectedArrivalTime(LocalDateTime.now());

            List<InboundDetail> inboundDetails = new ArrayList<>();
            for (ReturnDetail detail : details) {
                InboundDetail in = new InboundDetail();
                in.setProductId(detail.getProductId());
                in.setSkuCode(detail.getSkuCode());
                in.setProductName(detail.getProductName());
                in.setQuantity(detail.getQuantity());
                in.setExpectedQuantity(detail.getQuantity());
                in.setLocationCode(detail.getLocationCode());
                in.setBatchNo(detail.getBatchNo());
                in.setRemark("销售退货 " + order.getReturnNo()
                        + "，商品状况=" + ItemCondition.getDescription(detail.getItemCondition()));
                inboundDetails.add(in);
            }

            Long inboundId = warehouseService.createInboundOrder(inbound, inboundDetails);
            // 📌 **必须 confirm**，否则库存不会真的增加 ——
            //    createInboundOrder 只建单（status=0 待入库），
            //    真正的库位更新在 confirmInbound 里。
            warehouseService.confirmInbound(inboundId, inboundDetails);

            order.setGeneratedInboundId(inboundId);
            order.setStatus(ReturnStatus.RECEIVED.getCode());

            log.info("销售退货已收货: {} → 入库单 {}", order.getReturnNo(), inboundId);
            return inboundId;
        }

        // 采购退货：我们把货退给供应商 → 仓库发货 → 生成出库单
        OutboundOrder outbound = new OutboundOrder();
        outbound.setWarehouseId(order.getWarehouseId());
        outbound.setOutboundType(OutboundType.RETURN.getCode());
        outbound.setCustomerName(order.getPartnerName());
        outbound.setExpectedShipTime(LocalDateTime.now());

        List<OutboundDetail> outboundDetails = new ArrayList<>();
        for (ReturnDetail detail : details) {
            OutboundDetail out = new OutboundDetail();
            out.setProductId(detail.getProductId());
            out.setSkuCode(detail.getSkuCode());
            out.setProductName(detail.getProductName());
            out.setQuantity(detail.getQuantity());
            out.setLocationCode(detail.getLocationCode());
            out.setBatchNo(detail.getBatchNo());
            out.setRemark("采购退货 " + order.getReturnNo());
            outboundDetails.add(out);
        }

        Long outboundId = warehouseService.createOutboundOrder(outbound, outboundDetails);
        // 📌 同样必须 confirm —— 否则库存不会真的减少
        warehouseService.confirmOutbound(outboundId);

        order.setGeneratedOutboundId(outboundId);
        order.setStatus(ReturnStatus.SHIPPED.getCode());

        log.info("采购退货已发出: {} → 出库单 {}", order.getReturnNo(), outboundId);
        return outboundId;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordRefund(Long returnOrderId, BigDecimal amount, String remark) {
        ReturnOrder order = requireOrder(returnOrderId);

        // 📌 退款只能发生在货已经收/发之后 ——
        //    没收到货就先退钱，等于白送。审核阶段就退款是真实会发生的错误操作。
        if (!ReturnStatus.RECEIVED.getCode().equals(order.getStatus())
                && !ReturnStatus.SHIPPED.getCode().equals(order.getStatus())) {
            throw new BusinessException("只有已收货/已发出的退货单可以登记退款，当前状态="
                    + ReturnStatus.getDescription(order.getStatus()));
        }

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("退款金额必须大于 0");
        }

        BigDecimal refunded = scale(order.getRefundedAmount()).add(scale(amount));
        BigDecimal total = scale(order.getRefundAmount());
        if (refunded.compareTo(total) > 0) {
            // ⚠️ 超退等于白送钱，而且没有单据能对上
            throw new BusinessException(String.format(
                    "退款金额 %s 超过剩余应退金额 %s（应退 %s - 已退 %s）",
                    scale(amount).toPlainString(),
                    total.subtract(scale(order.getRefundedAmount())).toPlainString(),
                    total.toPlainString(), scale(order.getRefundedAmount()).toPlainString()));
        }

        order.setRefundedAmount(refunded);
        order.setRemark(remark == null ? order.getRemark() : remark);
        order.setUpdateTime(LocalDateTime.now());
        returnOrderMapper.updateById(order);

        log.info("退货单登记退款: {} 本次={} 累计={}/{}", order.getReturnNo(),
                scale(amount).toPlainString(), refunded.toPlainString(), total.toPlainString());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeReturnOrder(Long returnOrderId) {
        ReturnOrder order = requireOrder(returnOrderId);

        if (!ReturnStatus.RECEIVED.getCode().equals(order.getStatus())
                && !ReturnStatus.SHIPPED.getCode().equals(order.getStatus())) {
            throw new BusinessException("只有已收货/已发出的退货单可以完成，当前状态="
                    + ReturnStatus.getDescription(order.getStatus()));
        }

        // 📌 **未结清不许完成** —— 这是留「收了货没退钱」这个清单的唯一办法。
        //    若允许带着未退金额进 COMPLETED，这个状态就变成了「什么都不保证」，
        //    财务再也没法按状态筛出待办。
        BigDecimal remaining = scale(order.getRefundAmount()).subtract(scale(order.getRefundedAmount()));
        if (remaining.compareTo(BigDecimal.ZERO) > 0) {
            throw new BusinessException("还有 " + remaining.toPlainString()
                    + " 未退/未收，不能完成（应退 " + scale(order.getRefundAmount()).toPlainString()
                    + " - 已退 " + scale(order.getRefundedAmount()).toPlainString() + "）");
        }

        order.setStatus(ReturnStatus.COMPLETED.getCode());
        order.setCompletedTime(LocalDateTime.now());
        order.setUpdateTime(LocalDateTime.now());
        returnOrderMapper.updateById(order);

        log.info("退货单已完成: {}", order.getReturnNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelReturnOrder(Long returnOrderId, String reason) {
        ReturnOrder order = requireOrder(returnOrderId);

        // 📌 已收发货的单据**不能取消** —— 库存已经动了，
        //    取消只会让「库存变了但单据说没发生」这种矛盾留在库里。
        //    要撤销得走反向出入库（那是另一条流程）。
        if (!ReturnStatus.APPLIED.getCode().equals(order.getStatus())
                && !ReturnStatus.APPROVED.getCode().equals(order.getStatus())) {
            throw new BusinessException("只有已申请/已审核的退货单可以取消（已收发货的库存已变动），当前状态="
                    + ReturnStatus.getDescription(order.getStatus()));
        }

        order.setStatus(ReturnStatus.CANCELLED.getCode());
        order.setRemark(reason);
        order.setUpdateTime(LocalDateTime.now());
        returnOrderMapper.updateById(order);

        log.info("退货单已取消: {} 原因={}", order.getReturnNo(), reason);
    }

    // ==================== 内部 ====================

    private ReturnOrder requireOrder(Long returnOrderId) {
        if (returnOrderId == null) {
            throw new BusinessException("退货单 ID 不能为空");
        }
        ReturnOrder order = returnOrderMapper.selectById(returnOrderId);
        if (order == null) {
            throw new BusinessException("退货单不存在");
        }
        return order;
    }

    private void requireStatus(ReturnOrder order, ReturnStatus expected, String message) {
        if (!expected.getCode().equals(order.getStatus())) {
            throw new BusinessException(message + "，当前状态="
                    + ReturnStatus.getDescription(order.getStatus()));
        }
    }

    private void validateDetail(ReturnDetail detail) {
        if (detail == null) {
            throw new BusinessException("退货明细不能为空");
        }
        if (detail.getProductId() == null) {
            throw new BusinessException("退货明细的商品不能为空");
        }
        if (detail.getQuantity() == null || detail.getQuantity() <= 0) {
            throw new BusinessException("退货数量必须大于 0");
        }
        if (detail.getUnitPrice() == null || detail.getUnitPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("退货单价不能为负");
        }

        // 📌 **「退的比买的多」必须在创建时拦住** ——
        //    否则库里货凭空变多，财务那边退款金额也对不上。
        //    originalQuantity 传 null/0 表示「不知道原单数量」，此时不拦（由审核人判断）。
        Integer original = detail.getOriginalQuantity();
        if (original != null && original > 0 && detail.getQuantity() > original) {
            throw new BusinessException(String.format(
                    "退货数量 %d 超过原单数量 %d（商品 %s）",
                    detail.getQuantity(), original,
                    detail.getSkuCode() == null ? detail.getProductId() : detail.getSkuCode()));
        }
    }

    private String normalizeReturnType(String returnType) {
        if (returnType == null || returnType.isBlank()) {
            throw new BusinessException("退货类型不能为空（可选："
                    + Arrays.stream(ReturnType.values()).map(ReturnType::getCode)
                    .collect(Collectors.joining("/")) + "）");
        }
        String normalized = returnType.trim().toUpperCase(Locale.ROOT);
        if (ReturnType.getByCode(normalized) == null) {
            throw new BusinessException("退货类型不合法：" + returnType + "（可选："
                    + Arrays.stream(ReturnType.values()).map(ReturnType::getCode)
                    .collect(Collectors.joining("/")) + "）");
        }
        return normalized;
    }

    /**
     * 往来单位类型：调用方没传就按退货类型推。
     *
     * <p>📌 销售退货对客户、采购退货对供应商 —— 这层对应关系是**业务常识**，
     * 让调用方自己填只会填错。填错的后果是「销售退货挂在供应商名下」，
     * 往来对账时这笔钱算到供应商头上。</p>
     */
    private String normalizePartnerType(String partnerType, String returnType) {
        if (partnerType == null || partnerType.isBlank()) {
            return ReturnType.SALES.getCode().equals(returnType)
                    ? ReturnPartnerType.CUSTOMER.getCode()
                    : ReturnPartnerType.SUPPLIER.getCode();
        }
        String normalized = partnerType.trim().toUpperCase(Locale.ROOT);
        if (ReturnPartnerType.getByCode(normalized) == null) {
            throw new BusinessException("往来单位类型不合法：" + partnerType + "（可选："
                    + Arrays.stream(ReturnPartnerType.values()).map(ReturnPartnerType::getCode)
                    .collect(Collectors.joining("/")) + "）");
        }
        return normalized;
    }

    private String normalizeStatus(String status) {
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (ReturnStatus.getByCode(normalized) == null) {
            throw new BusinessException("退货状态不合法：" + status + "（可选："
                    + Arrays.stream(ReturnStatus.values()).map(ReturnStatus::getCode)
                    .collect(Collectors.joining("/")) + "）");
        }
        return normalized;
    }

    private String normalizeItemCondition(String condition) {
        if (condition == null || condition.isBlank()) {
            return ItemCondition.GOOD.getCode();
        }
        String normalized = condition.trim().toUpperCase(Locale.ROOT);
        if (ItemCondition.getByCode(normalized) == null) {
            throw new BusinessException("商品状况不合法：" + condition + "（可选："
                    + Arrays.stream(ItemCondition.values()).map(ItemCondition::getCode)
                    .collect(Collectors.joining("/")) + "）");
        }
        return normalized;
    }

    private static BigDecimal scale(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(2) : value.setScale(2, RoundingMode.HALF_UP);
    }

    private String generateReturnNo() {
        return "RTN" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%04d", new Random().nextInt(10000));
    }
}
