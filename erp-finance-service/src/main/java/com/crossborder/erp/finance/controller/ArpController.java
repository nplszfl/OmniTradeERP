package com.crossborder.erp.finance.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.crossborder.erp.common.exception.BizException;
import com.crossborder.erp.common.result.Result;
import com.crossborder.erp.finance.dto.ArpBillQuery;
import com.crossborder.erp.finance.dto.ArpBillRequest;
import com.crossborder.erp.finance.dto.ArpSettleRequest;
import com.crossborder.erp.finance.entity.ArpBill;
import com.crossborder.erp.finance.entity.ArpSettlement;
import com.crossborder.erp.finance.enums.ArpBillStatus;
import com.crossborder.erp.finance.enums.ArpDirection;
import com.crossborder.erp.finance.enums.ArpPartnerType;
import com.crossborder.erp.finance.service.ArpService;
import com.crossborder.erp.finance.vo.ArpBillVO;
import com.crossborder.erp.finance.vo.ArpReconciliationVO;
import com.crossborder.erp.finance.vo.ArpSettlementVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * 应收应付 Controller
 *
 * <p>补齐 issue #12 清单 4 的缺口：应收账款 / 应付账款 / 收付款核销 / 坏账核销 / 往来对账。
 * 路径挂在 {@code /finance/arp/**} 下，网关已有 {@code /api/finance/**} 路由，无需改网关。</p>
 *
 * <p><b>响应形状</b>：全部用 {@code Result<T>} 包装 —— 前端 axios 拦截器是
 * {@code response => response.data}，配合 {@code unwrapPage} 解包，
 * 与 {@code /finance/flow/list} 保持同一套约定。</p>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Slf4j
@RestController
@RequestMapping("/finance/arp")
@RequiredArgsConstructor
public class ArpController {

    private final ArpService arpService;

    // ==================== 单据 ====================

    /**
     * 分页查应收应付单据
     */
    @GetMapping("/bill/list")
    public Result<Page<ArpBillVO>> listBills(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) String partnerType,
            @RequestParam(required = false) Long partnerId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String dueDateFrom,
            @RequestParam(required = false) String dueDateTo,
            @RequestParam(required = false) Boolean overdueOnly,
            @RequestParam(required = false) String keyword) {

        ArpBillQuery query = new ArpBillQuery();
        query.setPage(current);
        query.setSize(size);
        query.setDirection(parseDirection(direction));
        query.setPartnerType(parsePartnerType(partnerType));
        query.setPartnerId(partnerId);
        query.setStatus(parseBillStatus(status));
        query.setDueDateFrom(parseDate(dueDateFrom));
        query.setDueDateTo(parseDate(dueDateTo));
        query.setOverdueOnly(overdueOnly);
        query.setKeyword(keyword);

        Page<ArpBill> bills = arpService.listBills(query);
        Page<ArpBillVO> page = new Page<>(bills.getCurrent(), bills.getSize(), bills.getTotal());
        page.setRecords(bills.getRecords().stream().map(this::toBillVO).collect(Collectors.toList()));
        return Result.success(page);
    }

    /**
     * 单据详情
     */
    @GetMapping("/bill/{id}")
    public Result<ArpBillVO> getBill(@PathVariable Long id) {
        ArpBill bill = arpService.getBillById(id);
        if (bill == null) {
            throw new BizException("单据不存在");
        }
        return Result.success(toBillVO(bill));
    }

    /**
     * 创建应收 / 应付单据
     */
    @PostMapping("/bill")
    public Result<ArpBillVO> createBill(@RequestBody ArpBillRequest request) {
        ArpBill bill = new ArpBill();
        bill.setDirection(parseDirection(request.getDirection()));
        bill.setPartnerType(parsePartnerType(request.getPartnerType()));
        bill.setPartnerId(request.getPartnerId());
        bill.setPartnerName(request.getPartnerName());
        bill.setOrderNo(request.getOrderNo());
        bill.setCurrency(request.getCurrency());
        bill.setTotalAmount(request.getTotalAmount());
        bill.setDueDate(request.getDueDate());
        bill.setRemark(request.getRemark());

        Long id = arpService.createBill(bill);
        return Result.success(toBillVO(arpService.getBillById(id)));
    }

    /**
     * 删除单据（已有核销记录的不允许删）
     */
    @DeleteMapping("/bill/{id}")
    public Result<Void> deleteBill(@PathVariable Long id) {
        arpService.deleteBill(id);
        return Result.success();
    }

    // ==================== 核销 ====================

    /**
     * 收付款核销（落流水 + 改账户余额）
     */
    @PostMapping("/bill/{id}/payment")
    public Result<ArpSettlementVO> settleByPayment(
            @PathVariable Long id,
            @RequestBody ArpSettleRequest request) {
        Long settlementId = arpService.settleByPayment(
                id, request.getAccountId(), request.getCategoryId(),
                request.getAmount(), request.getSettleTime(), request.getRemark());
        return Result.success(toSettlementVO(findSettlement(id, settlementId)));
    }

    /**
     * 坏账核销（<b>不动任何资金账户</b>）
     */
    @PostMapping("/bill/{id}/writeoff")
    public Result<ArpSettlementVO> settleByWriteOff(
            @PathVariable Long id,
            @RequestBody ArpSettleRequest request) {
        Long settlementId = arpService.settleByWriteOff(
                id, request.getAmount(), request.getSettleTime(),
                request.getReason(), request.getRemark());
        return Result.success(toSettlementVO(findSettlement(id, settlementId)));
    }

    /**
     * 撤销核销（收付款核销会同时冲掉流水与账户余额）
     */
    @PostMapping("/settlement/{id}/reverse")
    public Result<Void> reverseSettlement(
            @PathVariable Long id,
            @RequestParam(required = false) String reason) {
        arpService.reverseSettlement(id, reason);
        return Result.success();
    }

    /**
     * 某张单据的核销记录（按核销时间升序）
     */
    @GetMapping("/bill/{id}/settlements")
    public Result<List<ArpSettlementVO>> listSettlements(@PathVariable Long id) {
        return Result.success(arpService.listSettlements(id).stream()
                .map(this::toSettlementVO).collect(Collectors.toList()));
    }

    // ==================== 往来对账 ====================

    /**
     * 往来对账：单据侧 vs 核销侧
     */
    @GetMapping("/reconcile")
    public Result<ArpReconciliationVO> reconcile(
            @RequestParam String partnerType,
            @RequestParam Long partnerId,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        return Result.success(arpService.reconcile(
                partnerType, partnerId, parseDate(startDate), parseDate(endDate)));
    }

    // ==================== 装配 ====================

    private ArpSettlement findSettlement(Long billId, Long settlementId) {
        return arpService.listSettlements(billId).stream()
                .filter(s -> s.getId().equals(settlementId))
                .findFirst()
                .orElseThrow(() -> new BizException("核销记录写入后未找到"));
    }

    private ArpBillVO toBillVO(ArpBill bill) {
        ArpBillVO vo = new ArpBillVO();
        vo.setId(bill.getId());
        vo.setBillNo(bill.getBillNo());
        vo.setDirection(lower(bill.getDirection() == null ? null : bill.getDirection().name()));
        vo.setDirectionLabel(bill.getDirection() == null ? null : bill.getDirection().getDescription());
        vo.setPartnerType(lower(bill.getPartnerType() == null ? null : bill.getPartnerType().name()));
        vo.setPartnerId(bill.getPartnerId());
        vo.setPartnerName(bill.getPartnerName());
        vo.setOrderNo(bill.getOrderNo());
        vo.setCurrency(bill.getCurrency());
        vo.setTotalAmount(bill.getTotalAmount());
        vo.setSettledAmount(bill.getSettledAmount());
        vo.setWrittenOffAmount(bill.getWrittenOffAmount());
        vo.setBalance(bill.getBalance());
        vo.setDueDate(bill.getDueDate());
        vo.setStatus(lower(bill.getStatus() == null ? null : bill.getStatus().name()));
        vo.setStatusLabel(bill.getStatus() == null ? null : bill.getStatus().getDescription());
        vo.setRemark(bill.getRemark());
        vo.setCreateTime(bill.getCreateTime());

        // 📌 逾期判定必须带「仍有未结余额」这个条件 —— 只判到期日会把
        //    「已全额结清但到期日过了」的单据也算成逾期 → 逾期报表虚高。
        boolean hasBalance = bill.getBalance() != null
                && bill.getBalance().compareTo(BigDecimal.ZERO) > 0;
        boolean pastDue = bill.getDueDate() != null && bill.getDueDate().isBefore(LocalDate.now());
        vo.setOverdue(hasBalance && pastDue);
        vo.setOverdueDays(vo.getOverdue()
                ? (int) ChronoUnit.DAYS.between(bill.getDueDate(), LocalDate.now()) : 0);
        return vo;
    }

    private ArpSettlementVO toSettlementVO(ArpSettlement settlement) {
        ArpSettlementVO vo = new ArpSettlementVO();
        vo.setId(settlement.getId());
        vo.setSettlementNo(settlement.getSettlementNo());
        vo.setBillId(settlement.getBillId());
        vo.setSettlementType(lower(settlement.getSettlementType() == null
                ? null : settlement.getSettlementType().name()));
        vo.setSettlementTypeLabel(settlement.getSettlementType() == null
                ? null : settlement.getSettlementType().getDescription());
        vo.setAccountId(settlement.getAccountId());
        vo.setRecordId(settlement.getRecordId());
        vo.setAmount(settlement.getAmount());
        vo.setSettleTime(settlement.getSettleTime());
        vo.setReason(settlement.getReason());
        vo.setRemark(settlement.getRemark());
        vo.setCreateTime(settlement.getCreateTime());
        return vo;
    }

    private static String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }

    private static ArpDirection parseDirection(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        ArpDirection direction = ArpDirection.getByCode(value.toUpperCase(Locale.ROOT));
        if (direction == null) {
            throw new BizException("方向必须是 receivable 应收 或 payable 应付，实际为 " + value);
        }
        return direction;
    }

    private static ArpPartnerType parsePartnerType(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        ArpPartnerType type = ArpPartnerType.getByCode(value.toUpperCase(Locale.ROOT));
        if (type == null) {
            throw new BizException("往来单位类型必须是 customer 或 supplier，实际为 " + value);
        }
        return type;
    }

    private static ArpBillStatus parseBillStatus(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        ArpBillStatus status = ArpBillStatus.getByCode(value.toUpperCase(Locale.ROOT));
        if (status == null) {
            throw new BizException("状态必须是 open / partial / settled / written_off，实际为 " + value);
        }
        return status;
    }

    private static LocalDate parseDate(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        return LocalDate.parse(value);
    }
}
