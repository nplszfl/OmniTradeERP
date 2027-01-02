package com.crossborder.erp.finance.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.crossborder.erp.common.exception.BizException;
import com.crossborder.erp.finance.dto.ArpBillQuery;
import com.crossborder.erp.finance.entity.ArpBill;
import com.crossborder.erp.finance.entity.ArpSettlement;
import com.crossborder.erp.finance.entity.FinanceAccount;
import com.crossborder.erp.finance.entity.FinanceRecord;
import com.crossborder.erp.finance.enums.ArpBillStatus;
import com.crossborder.erp.finance.enums.ArpDirection;
import com.crossborder.erp.finance.enums.ArpPartnerType;
import com.crossborder.erp.finance.enums.ArpSettlementType;
import com.crossborder.erp.finance.enums.FinanceType;
import com.crossborder.erp.finance.mapper.ArpBillMapper;
import com.crossborder.erp.finance.mapper.ArpSettlementMapper;
import com.crossborder.erp.finance.service.ArpService;
import com.crossborder.erp.finance.service.FinanceService;
import com.crossborder.erp.finance.vo.ArpReconciliationVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 应收应付服务实现
 *
 * <p>补齐 issue #12 清单 4 指出的缺口：应收账款 / 应付账款 / 收付款核销 /
 * 坏账核销 / 往来对账 —— 改之前整块不存在。</p>
 *
 * <p><b>本实现刻意守住的三条不变量</b>（都是「看起来能跑、但数据会烂」的地方）：</p>
 * <ol>
 *   <li><b>余额只由服务层算，不接受调用方传入</b> ——
 *       {@code balance = totalAmount - settledAmount - writtenOffAmount}，
 *       每次核销后重算并覆盖，不做「加减当前余额」这种会累积误差的写法。</li>
 *   <li><b>坏账核销绝不动资金账户</b> —— 只有 {@link ArpSettlementType#PAYMENT} 才落
 *       {@code fin_record} 流水、改 {@code fin_account.balance}。WRITEOFF 没有资金流动，
 *       写一条流水会让账户余额被凭空改掉 → 对账必然对不上。</li>
 *   <li><b>核销金额不许超过单据剩余余额</b> —— 否则会出现「单据已结清、余额却是负数」，
 *       而负余额在会计上不成立、在报表上会显示成「客户多付了钱」这种假象。</li>
 * </ol>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArpServiceImpl implements ArpService {

    private final ArpBillMapper billMapper;
    private final ArpSettlementMapper settlementMapper;
    private final FinanceService financeService;

    // ==================== 单据 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createBill(ArpBill bill) {
        validateBillForCreate(bill);

        bill.setBillNo(generateBillNo());
        bill.setCurrency(bill.getCurrency() == null || bill.getCurrency().isBlank()
                ? "USD" : bill.getCurrency());

        // 三个分量由服务层初始化，绝不接受调用方传入 —— 否则「建单时 balance 就对不上」
        // 会一路带到往来对账里，且没有任何地方会报错。
        BigDecimal total = scale(bill.getTotalAmount());
        bill.setTotalAmount(total);
        bill.setSettledAmount(BigDecimal.ZERO.setScale(2));
        bill.setWrittenOffAmount(BigDecimal.ZERO.setScale(2));
        bill.setBalance(total);
        bill.setStatus(ArpBillStatus.OPEN);
        bill.setCreateTime(LocalDateTime.now());
        bill.setUpdateTime(LocalDateTime.now());

        billMapper.insert(bill);
        log.info("创建{}单据: {} {} {}", bill.getDirection().getDescription(),
                bill.getBillNo(), bill.getPartnerName(), total.toPlainString());
        return bill.getId();
    }

    @Override
    public ArpBill getBillById(Long id) {
        return billMapper.selectById(id);
    }

    @Override
    public ArpBill getBillByNo(String billNo) {
        LambdaQueryWrapper<ArpBill> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ArpBill::getBillNo, billNo);
        return billMapper.selectOne(wrapper);
    }

    @Override
    public Page<ArpBill> listBills(ArpBillQuery query) {
        Page<ArpBill> page = new Page<>(query.getPage(), query.getSize());
        LambdaQueryWrapper<ArpBill> wrapper = new LambdaQueryWrapper<>();

        if (query.getDirection() != null) {
            wrapper.eq(ArpBill::getDirection, query.getDirection());
        }
        if (query.getPartnerType() != null) {
            wrapper.eq(ArpBill::getPartnerType, query.getPartnerType());
        }
        if (query.getPartnerId() != null) {
            wrapper.eq(ArpBill::getPartnerId, query.getPartnerId());
        }
        if (query.getStatus() != null) {
            wrapper.eq(ArpBill::getStatus, query.getStatus());
        }
        if (query.getDueDateFrom() != null) {
            wrapper.ge(ArpBill::getDueDate, query.getDueDateFrom());
        }
        if (query.getDueDateTo() != null) {
            wrapper.le(ArpBill::getDueDate, query.getDueDateTo());
        }
        if (Boolean.TRUE.equals(query.getOverdueOnly())) {
            // 📌 逾期 = 到期日 < 今天 **且** 还有未结余额。
            //    只判到期日会把「已全额结清但到期日过了」的单据也算成逾期 → 报表虚高。
            wrapper.lt(ArpBill::getDueDate, LocalDate.now())
                    .gt(ArpBill::getBalance, BigDecimal.ZERO);
        }
        if (query.getKeyword() != null && !query.getKeyword().isEmpty()) {
            String kw = query.getKeyword();
            wrapper.and(w -> w.like(ArpBill::getBillNo, kw)
                    .or().like(ArpBill::getOrderNo, kw)
                    .or().like(ArpBill::getPartnerName, kw));
        }

        wrapper.orderByDesc(ArpBill::getCreateTime);
        return billMapper.selectPage(page, wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteBill(Long billId) {
        ArpBill bill = requireBill(billId);

        // ⚠️ 有核销记录的单据不许删 —— 删掉单据会让核销记录变成孤儿，
        //    往来对账从此再也算不平，而且没有任何报错。要作废请全额核销。
        LambdaQueryWrapper<ArpSettlement> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ArpSettlement::getBillId, billId);
        Long count = settlementMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BizException("该单据已有 " + count + " 条核销记录，不能删除；要作废请先撤销核销或全额核销");
        }

        billMapper.deleteById(billId);
        log.info("删除{}单据: {}", bill.getDirection().getDescription(), bill.getBillNo());
    }

    // ==================== 核销 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long settleByPayment(Long billId, Long accountId, Long categoryId,
                                BigDecimal amount, LocalDateTime settleTime, String remark) {
        ArpBill bill = requireBill(billId);
        if (accountId == null) {
            throw new BizException("收付款核销必须指定资金账户");
        }
        BigDecimal payAmount = requirePositiveAmount(amount);
        requireNotExceedBalance(bill, payAmount);

        FinanceAccount account = financeService.getAccountById(accountId);
        if (account == null) {
            throw new BizException("资金账户不存在");
        }

        // 📌 **方向决定流水类型**：应收单收钱 = 收入，应付单付钱 = 支出。
        //    这一条如果弄反，账户余额会往反方向走，
        //    而 `fin_record` 的 before/after 快照照样自洽 → **单条流水看不出错，
        //    只有对账时才发现钱少了一倍**。
        FinanceType flowType = bill.getDirection() == ArpDirection.RECEIVABLE
                ? FinanceType.INCOME : FinanceType.EXPENSE;

        FinanceRecord record = new FinanceRecord();
        record.setAccountId(accountId);
        record.setType(flowType);
        record.setAmount(payAmount);
        record.setCategoryId(categoryId);
        record.setOrderNo(bill.getOrderNo());
        record.setRemark("核销" + bill.getDirection().getDescription() + "单 "
                + bill.getBillNo() + (remark == null ? "" : "：" + remark));
        // 📌 流水号由 recordFinance 统一生成，这里**不要**自己设，
        //    否则会和它生成的那个撞 UNIQUE 约束（uk_record_no）→ 插入直接失败。
        Long recordId = financeService.recordFinance(record);

        ArpSettlement settlement = new ArpSettlement();
        settlement.setSettlementNo(generateSettlementNo());
        settlement.setBillId(billId);
        settlement.setSettlementType(ArpSettlementType.PAYMENT);
        settlement.setAccountId(accountId);
        settlement.setRecordId(recordId);
        settlement.setAmount(payAmount);
        settlement.setSettleTime(settleTime == null ? LocalDateTime.now() : settleTime);
        settlement.setRemark(remark);
        settlement.setCreateTime(LocalDateTime.now());
        settlement.setUpdateTime(LocalDateTime.now());
        settlementMapper.insert(settlement);

        bill.setSettledAmount(scale(bill.getSettledAmount()).add(payAmount));
        applyBillBalance(bill);

        log.info("收付款核销: {} {} {}", bill.getBillNo(), settlement.getSettlementNo(),
                payAmount.toPlainString());
        return settlement.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long settleByWriteOff(Long billId, BigDecimal amount,
                                 LocalDateTime settleTime, String reason, String remark) {
        ArpBill bill = requireBill(billId);
        if (reason == null || reason.isBlank()) {
            throw new BizException("坏账核销必须填写核销原因");
        }
        BigDecimal offAmount = requirePositiveAmount(amount);
        requireNotExceedBalance(bill, offAmount);

        // 📌 **坏账核销不落 fin_record、不动账户余额** ——
        //    没有资金流动。写成流水会让账户余额被凭空改掉，
        //    `reconcile()` 会报「账户余额与流水对不上」，而且金额差正好是核销额，
        //    排查时根本想不到是坏账核销干的。
        ArpSettlement settlement = new ArpSettlement();
        settlement.setSettlementNo(generateSettlementNo());
        settlement.setBillId(billId);
        settlement.setSettlementType(ArpSettlementType.WRITEOFF);
        settlement.setAccountId(null);
        settlement.setRecordId(null);
        settlement.setAmount(offAmount);
        settlement.setSettleTime(settleTime == null ? LocalDateTime.now() : settleTime);
        settlement.setReason(reason);
        settlement.setRemark(remark);
        settlement.setCreateTime(LocalDateTime.now());
        settlement.setUpdateTime(LocalDateTime.now());
        settlementMapper.insert(settlement);

        bill.setWrittenOffAmount(scale(bill.getWrittenOffAmount()).add(offAmount));
        applyBillBalance(bill);

        log.info("坏账核销: {} {} {} 原因={}", bill.getBillNo(), settlement.getSettlementNo(),
                offAmount.toPlainString(), reason);
        return settlement.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseSettlement(Long settlementId, String reason) {
        ArpSettlement settlement = settlementMapper.selectById(settlementId);
        if (settlement == null) {
            throw new BizException("核销记录不存在");
        }
        ArpBill bill = requireBill(settlement.getBillId());

        if (settlement.getSettlementType() == ArpSettlementType.PAYMENT) {
            // 📌 **收付款核销必须把流水一起冲掉** —— 只减单据余额会留下
            //    「账户里多了钱、单据上却少了一笔核销」的悬空资金，
            //    而且 `fin_record` 是账户余额的唯一来源 → 对账从此不平。
            Long recordId = settlement.getRecordId();
            if (recordId == null) {
                throw new BizException("核销记录 " + settlement.getSettlementNo()
                        + " 缺少关联流水，无法撤销（请人工核查）");
            }
            FinanceRecord record = financeService.getRecordById(recordId);
            if (record == null) {
                throw new BizException("关联流水 " + recordId + " 已不存在，无法撤销（请人工核查）");
            }
            // 📌 用 deleteRecord 而不是 voidRecord —— 后者会把 status 改成 VOIDED 留痕，
            //    但那条流水的 before/after 快照仍参与 reconcile 的连续性校验，
            //    会报「余额不连续」。撤销核销的语义是「这笔没发生过」，所以整条删除。
            financeService.deleteRecord(recordId);

            bill.setSettledAmount(scale(bill.getSettledAmount()).subtract(scale(settlement.getAmount())));
        } else {
            bill.setWrittenOffAmount(scale(bill.getWrittenOffAmount())
                    .subtract(scale(settlement.getAmount())));
        }

        settlementMapper.deleteById(settlementId);
        applyBillBalance(bill);

        log.info("撤销核销: {} 原因={}", settlement.getSettlementNo(), reason);
    }

    @Override
    public List<ArpSettlement> listSettlements(Long billId) {
        LambdaQueryWrapper<ArpSettlement> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ArpSettlement::getBillId, billId)
                .orderByAsc(ArpSettlement::getSettleTime)
                .orderByAsc(ArpSettlement::getId);
        return settlementMapper.selectList(wrapper);
    }

    // ==================== 往来对账 ====================

    @Override
    public ArpReconciliationVO reconcile(String partnerType, Long partnerId,
                                         LocalDate startDate, LocalDate endDate) {
        ArpPartnerType type = ArpPartnerType.getByCode(
                partnerType == null ? null : partnerType.toUpperCase());
        if (type == null) {
            throw new BizException("往来单位类型必须是 CUSTOMER 或 SUPPLIER");
        }
        if (partnerId == null) {
            throw new BizException("往来单位 ID 不能为空");
        }

        LambdaQueryWrapper<ArpBill> billWrapper = new LambdaQueryWrapper<>();
        billWrapper.eq(ArpBill::getPartnerType, type)
                .eq(ArpBill::getPartnerId, partnerId);
        if (startDate != null) {
            billWrapper.ge(ArpBill::getCreateTime, startDate.atStartOfDay());
        }
        if (endDate != null) {
            billWrapper.lt(ArpBill::getCreateTime, endDate.plusDays(1).atStartOfDay());
        }
        List<ArpBill> bills = billMapper.selectList(billWrapper);

        ArpReconciliationVO vo = new ArpReconciliationVO();
        vo.setPartnerType(type.name().toLowerCase());
        vo.setPartnerId(partnerId);
        vo.setStartDate(startDate);
        vo.setEndDate(endDate);
        vo.setBillCount(bills.size());

        BigDecimal billTotal = BigDecimal.ZERO.setScale(2);
        BigDecimal billSettled = BigDecimal.ZERO.setScale(2);
        BigDecimal billWrittenOff = BigDecimal.ZERO.setScale(2);
        BigDecimal billBalance = BigDecimal.ZERO.setScale(2);
        List<String> errors = new ArrayList<>();

        for (ArpBill bill : bills) {
            BigDecimal total = scale(bill.getTotalAmount());
            BigDecimal settled = scale(bill.getSettledAmount());
            BigDecimal off = scale(bill.getWrittenOffAmount());
            BigDecimal balance = scale(bill.getBalance());

            billTotal = billTotal.add(total);
            billSettled = billSettled.add(settled);
            billWrittenOff = billWrittenOff.add(off);
            billBalance = billBalance.add(balance);

            // 📌 **逐单校验余额不变量** —— 只比对总额会掩盖「一张多、一张少」的错。
            //    例如 A 单多记 100、B 单少记 100 → 合计对得上，但两张单都错了。
            BigDecimal expectedBalance = total.subtract(settled).subtract(off);
            if (expectedBalance.compareTo(balance) != 0) {
                errors.add(String.format("单据[%s]余额不平: 应为 %s，实为 %s（总 %s - 已核销 %s - 坏账 %s）",
                        bill.getBillNo(), expectedBalance.toPlainString(), balance.toPlainString(),
                        total.toPlainString(), settled.toPlainString(), off.toPlainString()));
            }
        }

        // 核销侧：把每张单的核销记录捞出来加总
        BigDecimal paymentTotal = BigDecimal.ZERO.setScale(2);
        BigDecimal writeoffTotal = BigDecimal.ZERO.setScale(2);
        int settlementCount = 0;

        for (ArpBill bill : bills) {
            List<ArpSettlement> settlements = listSettlements(bill.getId());
            BigDecimal paySum = BigDecimal.ZERO.setScale(2);
            BigDecimal offSum = BigDecimal.ZERO.setScale(2);
            for (ArpSettlement s : settlements) {
                BigDecimal amt = scale(s.getAmount());
                if (s.getSettlementType() == ArpSettlementType.PAYMENT) {
                    paySum = paySum.add(amt);
                } else {
                    offSum = offSum.add(amt);
                }
                settlementCount++;
            }
            paymentTotal = paymentTotal.add(paySum);
            writeoffTotal = writeoffTotal.add(offSum);

            // 📌 **单据侧 vs 核销侧逐单比对** —— 这是整个对账的核心：
            //    单据说「已核销 X」，核销表里却只有 X-Y → 少了一条核销记录，
            //    或者单据的 settled 字段被改脏了。两种都要抓。
            if (paySum.compareTo(scale(bill.getSettledAmount())) != 0) {
                errors.add(String.format("单据[%s]已收付金额 %s 与核销记录合计 %s 不一致",
                        bill.getBillNo(), scale(bill.getSettledAmount()).toPlainString(),
                        paySum.toPlainString()));
            }
            if (offSum.compareTo(scale(bill.getWrittenOffAmount())) != 0) {
                errors.add(String.format("单据[%s]坏账核销金额 %s 与核销记录合计 %s 不一致",
                        bill.getBillNo(), scale(bill.getWrittenOffAmount()).toPlainString(),
                        offSum.toPlainString()));
            }
        }

        BigDecimal settlementTotal = paymentTotal.add(writeoffTotal);
        BigDecimal difference = billSettled.add(billWrittenOff).subtract(settlementTotal);

        vo.setBillTotal(billTotal);
        vo.setBillSettled(billSettled);
        vo.setBillWrittenOff(billWrittenOff);
        vo.setBillBalance(billBalance);
        vo.setPaymentTotal(paymentTotal);
        vo.setWriteoffTotal(writeoffTotal);
        vo.setSettlementTotal(settlementTotal);
        vo.setDifference(difference);
        vo.setSettlementCount(settlementCount);
        vo.setErrors(errors);
        vo.setMatched(errors.isEmpty() && difference.compareTo(BigDecimal.ZERO) == 0);

        if (!vo.getMatched()) {
            log.warn("往来对账发现不一致: partnerType={} partnerId={} 差额={} 明细={}",
                    type, partnerId, difference.toPlainString(), errors);
        }
        return vo;
    }

    // ==================== 内部 ====================

    private ArpBill requireBill(Long billId) {
        if (billId == null) {
            throw new BizException("单据 ID 不能为空");
        }
        ArpBill bill = billMapper.selectById(billId);
        if (bill == null) {
            throw new BizException("单据不存在");
        }
        return bill;
    }

    private void validateBillForCreate(ArpBill bill) {
        if (bill == null) {
            throw new BizException("单据不能为空");
        }
        if (bill.getDirection() == null) {
            throw new BizException("方向必须是 RECEIVABLE 应收 或 PAYABLE 应付");
        }
        if (bill.getPartnerType() == null) {
            throw new BizException("往来单位类型必须是 CUSTOMER 或 SUPPLIER");
        }
        if (bill.getPartnerId() == null) {
            throw new BizException("往来单位 ID 不能为空");
        }
        if (bill.getPartnerName() == null || bill.getPartnerName().isBlank()) {
            throw new BizException("往来单位名称不能为空");
        }
        requirePositiveAmount(bill.getTotalAmount());
    }

    private BigDecimal requirePositiveAmount(BigDecimal amount) {
        if (amount == null) {
            throw new BizException("金额不能为空");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException("金额必须大于 0，实际为 " + amount.toPlainString());
        }
        return scale(amount);
    }

    private void requireNotExceedBalance(ArpBill bill, BigDecimal amount) {
        BigDecimal balance = scale(bill.getBalance());
        if (amount.compareTo(balance) > 0) {
            // ⚠️ 允许超核销会造出「单据已结清、余额为负」——
            //    负余额在会计上不成立，报表上会显示成「客户多付了钱」这种假象。
            throw new BizException(String.format(
                    "核销金额 %s 超过单据剩余余额 %s（单据 %s）",
                    amount.toPlainString(), balance.toPlainString(), bill.getBillNo()));
        }
    }

    /**
     * 重算并覆盖单据余额与状态。
     *
     * <p>📌 <b>为什么是「重算」而不是「加减当前余额」</b>：后者会把任何一次
     * 算错（或被外部脚本改脏）的余额**永久背下去**，而且永远不再报错；
     * 重算每次都从三个分量推导出正确值，单据自愈。</p>
     */
    private void applyBillBalance(ArpBill bill) {
        BigDecimal total = scale(bill.getTotalAmount());
        BigDecimal settled = scale(bill.getSettledAmount());
        BigDecimal off = scale(bill.getWrittenOffAmount());
        BigDecimal balance = total.subtract(settled).subtract(off);

        bill.setTotalAmount(total);
        bill.setSettledAmount(settled);
        bill.setWrittenOffAmount(off);
        bill.setBalance(balance);
        bill.setStatus(resolveStatus(total, settled, off, balance));
        bill.setUpdateTime(LocalDateTime.now());
        billMapper.updateById(bill);
    }

    /**
     * 推状态。
     *
     * <p>📌 <b>WRITTEN_OFF 与 SETTLED 的区别</b>：全额坏账核销是「钱永远收不回来了」，
     * 全额收付是「钱到账了」—— 两者 {@code balance} 都是 0，但业务含义完全相反，
     * 混在一个状态里，报表上就再也分不出「结清」和「烂账」。</p>
     */
    private ArpBillStatus resolveStatus(BigDecimal total, BigDecimal settled,
                                        BigDecimal off, BigDecimal balance) {
        if (balance.compareTo(BigDecimal.ZERO) > 0) {
            boolean touched = settled.compareTo(BigDecimal.ZERO) > 0
                    || off.compareTo(BigDecimal.ZERO) > 0;
            return touched ? ArpBillStatus.PARTIAL : ArpBillStatus.OPEN;
        }
        return off.compareTo(BigDecimal.ZERO) > 0 ? ArpBillStatus.WRITTEN_OFF : ArpBillStatus.SETTLED;
    }

    private static BigDecimal scale(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(2) : value.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private String generateBillNo() {
        return "ARP" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%04d", new Random().nextInt(10000));
    }

    private String generateSettlementNo() {
        return "ARS" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%04d", new Random().nextInt(10000));
    }
}
