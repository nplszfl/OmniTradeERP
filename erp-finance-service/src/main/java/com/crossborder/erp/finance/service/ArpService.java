package com.crossborder.erp.finance.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.crossborder.erp.finance.dto.ArpBillQuery;
import com.crossborder.erp.finance.entity.ArpBill;
import com.crossborder.erp.finance.entity.ArpSettlement;
import com.crossborder.erp.finance.vo.ArpReconciliationVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 应收应付服务接口
 *
 * <p>补齐 issue #12 清单 4 指出的缺口 —— 改之前本模块只有「钱进/钱出的流水」，
 * 而「客户欠我多少、我欠供应商多少、收了多少、还剩多少」在库里根本不存在：
 * {@code FinanceType} 只有 INCOME / EXPENSE / REFUND 三个值，
 * 全仓 grep 不到 Receivable / Payable / BadDebt / writeOff 任何实现。</p>
 *
 * <p><b>收付款核销（PAYMENT）与坏账核销（WRITEOFF）是两条不同的路</b>：</p>
 * <ul>
 *   <li>PAYMENT —— 真金白银动了：落一条 {@code fin_record} 流水、改 {@code fin_account.balance}；</li>
 *   <li>WRITEOFF —— <b>没有资金流动</b>：不产生流水、不动账户余额，只减单据余额。</li>
 * </ul>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
public interface ArpService {

    // ==================== 单据 ====================

    /**
     * 创建应收 / 应付单据
     *
     * @return 单据 ID
     */
    Long createBill(ArpBill bill);

    /**
     * 按 ID 查单据
     */
    ArpBill getBillById(Long id);

    /**
     * 按单据号查单据
     */
    ArpBill getBillByNo(String billNo);

    /**
     * 分页查单据
     */
    Page<ArpBill> listBills(ArpBillQuery query);

    /**
     * 逻辑删除单据
     *
     * <p>⚠️ 已有核销记录的单据不允许删除 —— 删掉单据会让核销记录变成孤儿，
     * 往来对账从此再也算不平。要作废请用「全额核销」把余额清零。</p>
     */
    void deleteBill(Long billId);

    // ==================== 核销 ====================

    /**
     * 收付款核销：落一条财务流水 + 改账户余额 + 减单据余额
     *
     * @param billId      单据 ID
     * @param accountId   资金账户 ID（必填）
     * @param categoryId  流水分类 ID（可选）
     * @param amount      核销金额（必须 &gt; 0 且 ≤ 单据剩余余额）
     * @param settleTime  核销时间，null 取当前时间
     * @param remark      备注
     * @return 核销记录 ID
     */
    Long settleByPayment(Long billId, Long accountId, Long categoryId,
                         java.math.BigDecimal amount, java.time.LocalDateTime settleTime, String remark);

    /**
     * 坏账核销：<b>不动任何资金账户</b>，只减单据余额
     *
     * @param billId     单据 ID
     * @param amount     核销金额（必须 &gt; 0 且 ≤ 单据剩余余额）
     * @param settleTime 核销时间，null 取当前时间
     * @param reason     核销原因（必填，审计依据）
     * @param remark     备注
     * @return 核销记录 ID
     */
    Long settleByWriteOff(Long billId, java.math.BigDecimal amount,
                          java.time.LocalDateTime settleTime, String reason, String remark);

    /**
     * 撤销核销：回滚单据余额；若是收付款核销，同时反向冲销流水与账户余额
     *
     * @param settlementId 核销记录 ID
     * @param reason       撤销原因
     */
    void reverseSettlement(Long settlementId, String reason);

    /**
     * 查某张单据下的全部核销记录（按核销时间升序）
     */
    List<ArpSettlement> listSettlements(Long billId);

    // ==================== 往来对账 ====================

    /**
     * 往来对账：核验「单据侧」与「核销侧」是否一致
     *
     * <p>单据侧 {@code totalAmount - settledAmount - writtenOffAmount} 应恒等于 {@code balance}；
     * 核销侧 {@code SUM(amount)} 应恒等于 {@code settledAmount + writtenOffAmount}。
     * 两条链互相独立，所以能互相校验。</p>
     *
     * @param partnerType 往来单位类型
     * @param partnerId   往来单位 ID
     * @param startDate   对账区间起（含），null 不限
     * @param endDate     对账区间止（含），null 不限
     */
    ArpReconciliationVO reconcile(String partnerType, Long partnerId,
                                  LocalDate startDate, LocalDate endDate);
}
