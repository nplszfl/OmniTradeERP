package com.crossborder.erp.finance;

import com.crossborder.erp.common.exception.BizException;
import com.crossborder.erp.finance.entity.ArpBill;
import com.crossborder.erp.finance.entity.ArpSettlement;
import com.crossborder.erp.finance.entity.FinanceAccount;
import com.crossborder.erp.finance.enums.AccountStatus;
import com.crossborder.erp.finance.enums.ArpBillStatus;
import com.crossborder.erp.finance.enums.ArpDirection;
import com.crossborder.erp.finance.enums.ArpPartnerType;
import com.crossborder.erp.finance.enums.ArpSettlementType;
import com.crossborder.erp.finance.enums.FinanceType;
import com.crossborder.erp.finance.service.ArpService;
import com.crossborder.erp.finance.service.FinanceService;
import com.crossborder.erp.finance.vo.ArpReconciliationVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 应收应付集成测试（H2 + MyBatis-Plus，真实执行 SQL）
 *
 * <p>补齐 issue #12 清单 4 的缺口 —— 应收/应付、收付款核销、坏账核销、往来对账。
 * 本测试刻意**不 mock Mapper**：核销链路要同时改 {@code fin_arp_bill} /
 * {@code fin_arp_settlement} / {@code fin_record} / {@code fin_account} 四张表，
 * mock 掉之后「余额算错」「流水方向弄反」这类缺陷一个都测不出来。</p>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@SpringBootTest
@ActiveProfiles("test")
public class ArpServiceTest {

    @Autowired
    private ArpService arpService;

    @Autowired
    private FinanceService financeService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long accountId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM fin_arp_settlement");
        jdbcTemplate.update("DELETE FROM fin_arp_bill");
        jdbcTemplate.update("DELETE FROM fin_record");
        jdbcTemplate.update("DELETE FROM fin_account");
        jdbcTemplate.update("ALTER TABLE fin_arp_settlement ALTER COLUMN id RESTART WITH 1");
        jdbcTemplate.update("ALTER TABLE fin_arp_bill ALTER COLUMN id RESTART WITH 1");
        jdbcTemplate.update("ALTER TABLE fin_account ALTER COLUMN id RESTART WITH 1");
        jdbcTemplate.update("ALTER TABLE fin_record ALTER COLUMN id RESTART WITH 1");

        FinanceAccount account = new FinanceAccount();
        account.setName("测试银行账户");
        account.setCode("TEST-BANK");
        account.setAccountType("BANK");
        account.setCurrency("USD");
        account.setBalance(new BigDecimal("1000.00"));
        account.setStatus(AccountStatus.ACTIVE);
        accountId = financeService.createAccount(account);
    }

    // ---------------- 辅助 ----------------

    private void assertAmount(String expected, BigDecimal actual) {
        assertNotNull(actual, "金额不应为 null");
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "期望金额 " + expected + "，实际 " + actual.toPlainString());
    }

    /** 带说明的金额断言（说明写进断言消息，失败时能直接看出是哪个断言）。 */
    private void assertAmount(String expected, BigDecimal actual, String message) {
        assertNotNull(actual, message + "：金额不应为 null");
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                message + "：期望金额 " + expected + "，实际 " + actual.toPlainString());
    }

    private Long seedBill(ArpDirection direction, String total, String partnerName) {
        ArpBill bill = new ArpBill();
        bill.setDirection(direction);
        bill.setPartnerType(direction == ArpDirection.RECEIVABLE
                ? ArpPartnerType.CUSTOMER : ArpPartnerType.SUPPLIER);
        bill.setPartnerId(1L);
        bill.setPartnerName(partnerName);
        bill.setOrderNo("SO-TEST-001");
        bill.setTotalAmount(new BigDecimal(total));
        bill.setDueDate(LocalDate.now().plusDays(30));
        return arpService.createBill(bill);
    }

    private BigDecimal accountBalance() {
        return financeService.getAccountById(accountId).getBalance();
    }

    // ---------------- 单据创建 ----------------

    @Test
    @DisplayName("创建单据：三个分量由服务层初始化，余额 = 总额，不接受调用方传入")
    public void testCreateBillInitializesDerivedFields() {
        ArpBill bill = new ArpBill();
        bill.setDirection(ArpDirection.RECEIVABLE);
        bill.setPartnerType(ArpPartnerType.CUSTOMER);
        bill.setPartnerId(7L);
        bill.setPartnerName("ACME 客户");
        bill.setTotalAmount(new BigDecimal("500"));
        // 📌 故意塞脏值 —— 服务层必须全部覆盖，否则建单时就对不上账
        bill.setSettledAmount(new BigDecimal("999"));
        bill.setWrittenOffAmount(new BigDecimal("888"));
        bill.setBalance(new BigDecimal("777"));

        Long id = arpService.createBill(bill);
        ArpBill created = arpService.getBillById(id);

        assertNotNull(created.getBillNo(), "单据号必须自动生成");
        assertAmount("500", created.getTotalAmount());
        assertAmount("0", created.getSettledAmount());
        assertAmount("0", created.getWrittenOffAmount());
        assertAmount("500", created.getBalance());
        assertEquals(ArpBillStatus.OPEN, created.getStatus());
        assertEquals("USD", created.getCurrency(), "币种缺省 USD");
    }

    @Test
    @DisplayName("创建单据：缺必填项必须抛业务异常（400 而不是 500）")
    public void testCreateBillValidatesRequiredFields() {
        ArpBill noDirection = new ArpBill();
        noDirection.setPartnerType(ArpPartnerType.CUSTOMER);
        noDirection.setPartnerId(1L);
        noDirection.setPartnerName("X");
        noDirection.setTotalAmount(BigDecimal.ONE);
        assertThrows(BizException.class, () -> arpService.createBill(noDirection));

        ArpBill noPartnerName = new ArpBill();
        noPartnerName.setDirection(ArpDirection.RECEIVABLE);
        noPartnerName.setPartnerType(ArpPartnerType.CUSTOMER);
        noPartnerName.setPartnerId(1L);
        noPartnerName.setTotalAmount(BigDecimal.ONE);
        assertThrows(BizException.class, () -> arpService.createBill(noPartnerName));

        ArpBill zeroAmount = new ArpBill();
        zeroAmount.setDirection(ArpDirection.RECEIVABLE);
        zeroAmount.setPartnerType(ArpPartnerType.CUSTOMER);
        zeroAmount.setPartnerId(1L);
        zeroAmount.setPartnerName("X");
        zeroAmount.setTotalAmount(BigDecimal.ZERO);
        assertThrows(BizException.class, () -> arpService.createBill(zeroAmount));
    }

    // ---------------- 收付款核销 ----------------

    @Test
    @DisplayName("收付款核销（应收）：落 INCOME 流水、账户余额增加、单据余额减少、状态 PARTIAL")
    public void testSettleReceivableByPayment() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "1000", "ACME 客户");
        assertAmount("1000", accountBalance());

        Long settlementId = arpService.settleByPayment(
                billId, accountId, null, new BigDecimal("300"), null, "首付款");

        ArpBill bill = arpService.getBillById(billId);
        assertAmount("300", bill.getSettledAmount());
        assertAmount("0", bill.getWrittenOffAmount());
        assertAmount("700", bill.getBalance());
        assertEquals(ArpBillStatus.PARTIAL, bill.getStatus());

        // 应收收钱 → 账户余额增加
        assertAmount("1300", accountBalance());

        List<ArpSettlement> settlements = arpService.listSettlements(billId);
        assertEquals(1, settlements.size());
        ArpSettlement s = settlements.get(0);
        assertEquals(settlementId, s.getId());
        assertEquals(ArpSettlementType.PAYMENT, s.getSettlementType());
        assertNotNull(s.getRecordId(), "收付款核销必须落一条流水");
        assertEquals(accountId, s.getAccountId());

        // 流水方向必须是 INCOME（方向弄反 → 钱往反方向走，单条流水看不出错）
        assertEquals(FinanceType.INCOME, financeService.getRecordById(s.getRecordId()).getType());
    }

    @Test
    @DisplayName("收付款核销（应付）：落 EXPENSE 流水、账户余额减少")
    public void testSettlePayableByPayment() {
        Long billId = seedBill(ArpDirection.PAYABLE, "600", "供应商 B");

        arpService.settleByPayment(billId, accountId, null, new BigDecimal("600"), null, "全额付款");

        ArpBill bill = arpService.getBillById(billId);
        assertAmount("0", bill.getBalance());
        assertEquals(ArpBillStatus.SETTLED, bill.getStatus(), "全额收付 → SETTLED 而不是 WRITTEN_OFF");

        // 应付付钱 → 账户余额减少
        assertAmount("400", accountBalance());

        Long recordId = arpService.listSettlements(billId).get(0).getRecordId();
        assertEquals(FinanceType.EXPENSE, financeService.getRecordById(recordId).getType());
    }

    @Test
    @DisplayName("分多次收款：一对多核销，余额逐次递减，最后一次结清")
    public void testPartialPayments() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "1000", "ACME 客户");

        arpService.settleByPayment(billId, accountId, null, new BigDecimal("300"), null, "首款");
        assertAmount("700", arpService.getBillById(billId).getBalance());

        arpService.settleByPayment(billId, accountId, null, new BigDecimal("200"), null, "二款");
        assertAmount("500", arpService.getBillById(billId).getBalance());

        arpService.settleByPayment(billId, accountId, null, new BigDecimal("500"), null, "尾款");

        ArpBill bill = arpService.getBillById(billId);
        assertAmount("0", bill.getBalance());
        assertAmount("1000", bill.getSettledAmount());
        assertEquals(ArpBillStatus.SETTLED, bill.getStatus());
        assertEquals(3, arpService.listSettlements(billId).size());
        assertAmount("2000", accountBalance());
    }

    @Test
    @DisplayName("核销金额超过剩余余额必须拒绝 —— 否则会造出负余额")
    public void testSettleExceedingBalanceRejected() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "500", "ACME 客户");
        arpService.settleByPayment(billId, accountId, null, new BigDecimal("300"), null, null);

        BizException ex = assertThrows(BizException.class, () -> arpService.settleByPayment(
                billId, accountId, null, new BigDecimal("300"), null, null));
        assertTrue(ex.getMessage().contains("超过单据剩余余额"), "错误信息要能定位：实际=" + ex.getMessage());

        // 拒绝后状态不能被改脏
        ArpBill bill = arpService.getBillById(billId);
        assertAmount("200", bill.getBalance());
        assertAmount("300", bill.getSettledAmount());
        assertEquals(1, arpService.listSettlements(billId).size(), "失败的核销不能留下记录");
    }

    @Test
    @DisplayName("收付款核销不传资金账户必须拒绝")
    public void testPaymentWithoutAccountRejected() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "500", "ACME 客户");
        assertThrows(BizException.class, () -> arpService.settleByPayment(
                billId, null, null, new BigDecimal("100"), null, null));
    }

    // ---------------- 坏账核销 ----------------

    @Test
    @DisplayName("坏账核销：绝不动账户余额、不落流水，只减单据余额")
    public void testWriteOffDoesNotTouchAccount() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "1000", "ACME 客户");
        BigDecimal before = accountBalance();

        Long settlementId = arpService.settleByWriteOff(
                billId, new BigDecimal("400"), null, "客户破产", null);

        // 📌 核心断言：账户余额一分没动
        assertAmount(before.toPlainString(), accountBalance());

        ArpBill bill = arpService.getBillById(billId);
        assertAmount("0", bill.getSettledAmount());
        assertAmount("400", bill.getWrittenOffAmount());
        assertAmount("600", bill.getBalance());
        assertEquals(ArpBillStatus.PARTIAL, bill.getStatus());

        ArpSettlement s = arpService.listSettlements(billId).get(0);
        assertEquals(settlementId, s.getId());
        assertEquals(ArpSettlementType.WRITEOFF, s.getSettlementType());
        assertNull(s.getRecordId(), "坏账核销不能落流水 —— 没有资金流动");
        assertNull(s.getAccountId(), "坏账核销不能绑资金账户");
        assertEquals("客户破产", s.getReason());
    }

    @Test
    @DisplayName("全额坏账核销：状态是 WRITTEN_OFF 而不是 SETTLED")
    public void testFullWriteOffStatus() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "800", "ACME 客户");
        arpService.settleByWriteOff(billId, new BigDecimal("800"), null, "客户失联", null);

        ArpBill bill = arpService.getBillById(billId);
        assertAmount("0", bill.getBalance());
        assertEquals(ArpBillStatus.WRITTEN_OFF, bill.getStatus(),
                "全额坏账核销必须与「全额收付」区分开，否则报表分不出结清和烂账");
    }

    @Test
    @DisplayName("坏账核销必须填原因")
    public void testWriteOffRequiresReason() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "800", "ACME 客户");
        assertThrows(BizException.class, () -> arpService.settleByWriteOff(
                billId, new BigDecimal("100"), null, null, null));
        assertThrows(BizException.class, () -> arpService.settleByWriteOff(
                billId, new BigDecimal("100"), null, "   ", null));
    }

    @Test
    @DisplayName("混合核销：部分收 + 部分坏账 → 余额归零")
    public void testMixedSettlement() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "1000", "ACME 客户");

        arpService.settleByPayment(billId, accountId, null, new BigDecimal("600"), null, "收到一部分");
        arpService.settleByWriteOff(billId, new BigDecimal("400"), null, "尾款收不回", null);

        ArpBill bill = arpService.getBillById(billId);
        assertAmount("600", bill.getSettledAmount());
        assertAmount("400", bill.getWrittenOffAmount());
        assertAmount("0", bill.getBalance());
        assertEquals(ArpBillStatus.WRITTEN_OFF, bill.getStatus());
        assertAmount("1600", accountBalance(), "只有收付款那 600 进账");
    }

    // ---------------- 撤销核销 ----------------

    @Test
    @DisplayName("撤销收付款核销：回滚单据余额 + 冲掉流水 + 恢复账户余额")
    public void testReversePaymentSettlement() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "1000", "ACME 客户");
        Long settlementId = arpService.settleByPayment(
                billId, accountId, null, new BigDecimal("400"), null, null);
        assertAmount("1400", accountBalance());

        arpService.reverseSettlement(settlementId, "记错了");

        ArpBill bill = arpService.getBillById(billId);
        assertAmount("0", bill.getSettledAmount());
        assertAmount("1000", bill.getBalance());
        assertEquals(ArpBillStatus.OPEN, bill.getStatus());
        assertTrue(arpService.listSettlements(billId).isEmpty(), "撤销后核销记录要消失");
        assertAmount("1000", accountBalance(), "流水被冲掉，账户余额要回到原值");
    }

    @Test
    @DisplayName("撤销坏账核销：回滚单据余额，账户余额始终不动")
    public void testReverseWriteOffSettlement() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "1000", "ACME 客户");
        Long settlementId = arpService.settleByWriteOff(
                billId, new BigDecimal("400"), null, "客户破产", null);

        arpService.reverseSettlement(settlementId, "发现还能追回");

        ArpBill bill = arpService.getBillById(billId);
        assertAmount("0", bill.getWrittenOffAmount());
        assertAmount("1000", bill.getBalance());
        assertEquals(ArpBillStatus.OPEN, bill.getStatus());
        assertAmount("1000", accountBalance());
    }

    // ---------------- 删除保护 ----------------

    @Test
    @DisplayName("有核销记录的单据不许删 —— 否则核销记录变孤儿，对账再也算不平")
    public void testDeleteBillWithSettlementsRejected() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "1000", "ACME 客户");
        arpService.settleByPayment(billId, accountId, null, new BigDecimal("100"), null, null);

        BizException ex = assertThrows(BizException.class, () -> arpService.deleteBill(billId));
        assertTrue(ex.getMessage().contains("核销记录"), "错误信息要能定位：实际=" + ex.getMessage());
        assertNotNull(arpService.getBillById(billId), "单据必须还在");
    }

    @Test
    @DisplayName("没有核销记录的单据可以删（逻辑删除）")
    public void testDeleteBillWithoutSettlements() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "1000", "ACME 客户");
        arpService.deleteBill(billId);
        assertNull(arpService.getBillById(billId), "逻辑删除后查不到");
    }

    // ---------------- 往来对账 ----------------

    @Test
    @DisplayName("往来对账：正常核销后单据侧与核销侧一致")
    public void testReconcileMatched() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "1000", "ACME 客户");
        arpService.settleByPayment(billId, accountId, null, new BigDecimal("600"), null, null);
        arpService.settleByWriteOff(billId, new BigDecimal("400"), null, "尾款收不回", null);

        ArpReconciliationVO vo = arpService.reconcile("CUSTOMER", 1L, null, null);

        assertTrue(vo.getMatched(), "应该一致，errors=" + vo.getErrors());
        assertAmount("1000", vo.getBillTotal());
        assertAmount("600", vo.getBillSettled());
        assertAmount("400", vo.getBillWrittenOff());
        assertAmount("0", vo.getBillBalance());
        assertAmount("600", vo.getPaymentTotal());
        assertAmount("400", vo.getWriteoffTotal());
        assertAmount("1000", vo.getSettlementTotal());
        assertAmount("0", vo.getDifference());
        assertEquals(1, vo.getBillCount());
        assertEquals(2, vo.getSettlementCount());
        assertTrue(vo.getErrors() == null || vo.getErrors().isEmpty());
    }

    @Test
    @DisplayName("往来对账：单据余额被改脏必须被抓到（逐单校验，不只看合计）")
    public void testReconcileDetectsDirtyBalance() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "1000", "ACME 客户");
        arpService.settleByPayment(billId, accountId, null, new BigDecimal("400"), null, null);

        // 📌 模拟单据被外部脚本改脏：直接改库里的 balance
        jdbcTemplate.update("UPDATE fin_arp_bill SET balance = 999 WHERE id = ?", billId);

        ArpReconciliationVO vo = arpService.reconcile("CUSTOMER", 1L, null, null);

        assertFalse(vo.getMatched(), "余额被改脏必须报不一致");
        assertNotNull(vo.getErrors());
        assertFalse(vo.getErrors().isEmpty(), "必须有可定位的明细");
        assertTrue(vo.getErrors().stream().anyMatch(e -> e.contains("余额不平")),
                "明细要指出是余额问题：实际=" + vo.getErrors());
    }

    @Test
    @DisplayName("往来对账：核销记录被直接删掉（单据说已核销、核销表里没有）必须被抓到")
    public void testReconcileDetectsMissingSettlement() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "1000", "ACME 客户");
        arpService.settleByPayment(billId, accountId, null, new BigDecimal("400"), null, null);

        // 📌 模拟核销记录被物理删掉
        jdbcTemplate.update("DELETE FROM fin_arp_settlement WHERE bill_id = ?", billId);

        ArpReconciliationVO vo = arpService.reconcile("CUSTOMER", 1L, null, null);

        assertFalse(vo.getMatched(), "核销记录丢失必须报不一致");
        // 📌 difference = 单据侧已核销 − 核销侧实收 = 400 − 0 = +400
        //    （单据说自己被核销了 400，核销表里却一条都没有 → 正的差额表示「单据侧多」）
        assertAmount("400", vo.getDifference(), "差额 = 单据侧已核销 - 核销侧实收");
        assertTrue(vo.getErrors().stream().anyMatch(e -> e.contains("不一致")),
                "明细要指出是单据侧 vs 核销侧不一致：实际=" + vo.getErrors());
    }

    @Test
    @DisplayName("往来对账：非法往来单位类型必须拒绝")
    public void testReconcileRejectsBadPartnerType() {
        assertThrows(BizException.class, () -> arpService.reconcile("VENDOR", 1L, null, null));
        assertThrows(BizException.class, () -> arpService.reconcile("CUSTOMER", null, null, null));
    }

    @Test
    @DisplayName("往来对账：按日期区间过滤单据")
    public void testReconcileDateRange() {
        Long billId = seedBill(ArpDirection.RECEIVABLE, "1000", "ACME 客户");
        // 把单据创建时间挪到 10 天前
        jdbcTemplate.update("UPDATE fin_arp_bill SET create_time = ? WHERE id = ?",
                LocalDateTime.now().minusDays(10), billId);

        ArpReconciliationVO inRange = arpService.reconcile(
                "CUSTOMER", 1L, LocalDate.now().minusDays(30), LocalDate.now());
        assertEquals(1, inRange.getBillCount(), "区间内应该算上");

        ArpReconciliationVO outOfRange = arpService.reconcile(
                "CUSTOMER", 1L, LocalDate.now().minusDays(5), LocalDate.now());
        assertEquals(0, outOfRange.getBillCount(), "区间外不应该算上");
    }
}
