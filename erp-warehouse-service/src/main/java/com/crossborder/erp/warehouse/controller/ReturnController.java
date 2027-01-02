package com.crossborder.erp.warehouse.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.crossborder.erp.common.exception.BusinessException;
import com.crossborder.erp.common.result.Result;
import com.crossborder.erp.warehouse.entity.ReturnDetail;
import com.crossborder.erp.warehouse.entity.ReturnOrder;
import com.crossborder.erp.warehouse.service.ReturnService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * 退货 Controller（销售退货 / 采购退货）
 *
 * <p>补齐 issue #12 清单 2 的缺口。路径挂在 {@code /warehouse/return/**} 下，
 * 网关已有 {@code /api/warehouse/**} 路由，无需改网关。</p>
 *
 * <p>业务异常统一由 erp-common 的 {@code GlobalExceptionHandler} 处理，
 * Controller 层不做异常包装 —— 与 {@code InboundOutboundController} 保持一致。</p>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Slf4j
@RestController
@RequestMapping("/warehouse/return")
@RequiredArgsConstructor
public class ReturnController {

    private final ReturnService returnService;

    // ==================== 创建与查询 ====================

    /**
     * 创建退货单（含明细，状态 APPLIED 待审核）
     */
    @PostMapping("/orders")
    public Result<String> createReturnOrder(@RequestBody ReturnOrderRequest request) {
        List<ReturnDetail> details = request.getDetails() == null ? List.of() : request.getDetails();
        log.info("创建退货单请求: 仓库={}, 明细行数={}",
                request.getOrder() == null ? null : request.getOrder().getWarehouseId(), details.size());
        Long orderId = returnService.createReturnOrder(request.getOrder(), details);
        return Result.successId(orderId);
    }

    /**
     * 查退货单详情
     */
    @GetMapping("/orders/{returnOrderId}")
    public Result<ReturnOrder> getReturnOrder(@PathVariable Long returnOrderId) {
        return Result.success(returnService.getReturnOrder(returnOrderId));
    }

    /**
     * 分页查退货单
     */
    @GetMapping("/orders/page")
    public Result<Page<ReturnOrder>> listReturnOrders(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) String returnType,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(returnService.listReturnOrders(warehouseId, returnType, status, page, size));
    }

    /**
     * 查退货明细
     */
    @GetMapping("/orders/{returnOrderId}/details")
    public Result<List<ReturnDetail>> getReturnDetails(@PathVariable Long returnOrderId) {
        return Result.success(returnService.getReturnDetails(returnOrderId));
    }

    // ==================== 状态流转 ====================

    /**
     * 审核通过
     */
    @PostMapping("/orders/{returnOrderId}/approve")
    public Result<Void> approve(@PathVariable Long returnOrderId,
                               @RequestParam String approver) {
        returnService.approveReturnOrder(returnOrderId, approver);
        return Result.success();
    }

    /**
     * 审核驳回
     */
    @PostMapping("/orders/{returnOrderId}/reject")
    public Result<Void> reject(@PathVariable Long returnOrderId,
                               @RequestParam String approver,
                               @RequestParam String rejectReason) {
        returnService.rejectReturnOrder(returnOrderId, approver, rejectReason);
        return Result.success();
    }

    /**
     * 收发货：生成出入库单并真正动库存
     *
     * <p>📌 这是整个退货流程里唯一真正动库存的一步。</p>
     */
    @PostMapping("/orders/{returnOrderId}/receive-ship")
    public Result<String> receiveOrShip(@PathVariable Long returnOrderId) {
        Long generatedOrderId = returnService.receiveOrShipReturn(returnOrderId);
        return Result.successId(generatedOrderId);
    }

    /**
     * 登记退款（可分多次）
     */
    @PostMapping("/orders/{returnOrderId}/refund")
    public Result<Void> recordRefund(@PathVariable Long returnOrderId,
                                     @RequestBody RefundRequest request) {
        if (request == null || request.getAmount() == null) {
            throw new BusinessException("退款金额不能为空");
        }
        returnService.recordRefund(returnOrderId, request.getAmount(), request.getRemark());
        return Result.success();
    }

    /**
     * 完成退货（要求已收发货 + 款项结清）
     */
    @PostMapping("/orders/{returnOrderId}/complete")
    public Result<Void> complete(@PathVariable Long returnOrderId) {
        returnService.completeReturnOrder(returnOrderId);
        return Result.success();
    }

    /**
     * 取消退货单（仅已申请/已审核可取消）
     */
    @PostMapping("/orders/{returnOrderId}/cancel")
    public Result<Void> cancel(@PathVariable Long returnOrderId,
                               @RequestParam(required = false) String reason) {
        returnService.cancelReturnOrder(returnOrderId, reason);
        return Result.success();
    }

    /**
     * 退货单创建请求
     */
    @Data
    public static class ReturnOrderRequest {
        private ReturnOrder order;
        private List<ReturnDetail> details;
    }

    /**
     * 退款登记请求
     */
    @Data
    public static class RefundRequest {
        private BigDecimal amount;
        private String remark;
    }
}
