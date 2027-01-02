package com.crossborder.erp.warehouse;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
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
import com.crossborder.erp.warehouse.service.WarehouseService;
import com.crossborder.erp.warehouse.service.impl.ReturnServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 退货服务单元测试
 *
 * <p>补齐 issue #12 清单 2 的缺口 —— 销售退货 / 采购退货的独立业务流程。
 * 改之前 {@code InboundType.RETURN} / {@code OutboundType.RETURN} 只是两个枚举值，
 * 没有任何退货单实体。</p>
 *
 * <p><b>本测试刻意锁死的三件事</b>（都是「看起来能跑、但业务会错」的地方）：</p>
 * <ol>
 *   <li><b>退货数量不许超过原单数量</b> —— 否则库里货凭空变多；</li>
 *   <li><b>审核通过不动库存，只有收发货才动</b> —— 提前动会让可售量被一句「我要退货」改掉；</li>
 *   <li><b>收发货必须真的调 confirm</b> —— 只 create 不 confirm，库存不会变，
 *       单据却显示「已收货」。</li>
 * </ol>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@SuppressWarnings("unchecked")
public class ReturnServiceTest {

    private ReturnOrderMapper returnOrderMapper;
    private ReturnDetailMapper returnDetailMapper;
    private WarehouseService warehouseService;
    private ReturnServiceImpl returnService;

    private final Map<Long, ReturnOrder> orderStore = new HashMap<>();
    private final Map<Long, List<ReturnDetail>> detailStore = new HashMap<>();
    private long idGenerator = 5000L;

    @BeforeAll
    static void initTableInfo() {
        initTableInfo(ReturnOrder.class);
        initTableInfo(ReturnDetail.class);
    }

    private static void initTableInfo(Class<?> entityClass) {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        assistant.setCurrentNamespace(
                "com.crossborder.erp.warehouse.mapper." + entityClass.getSimpleName() + "Mapper");
        TableInfoHelper.initTableInfo(assistant, entityClass);
    }

    @BeforeEach
    void setUp() {
        orderStore.clear();
        detailStore.clear();
        idGenerator = 5000L;

        returnOrderMapper = mock(ReturnOrderMapper.class);
        returnDetailMapper = mock(ReturnDetailMapper.class);
        warehouseService = mock(WarehouseService.class);

        returnService = new ReturnServiceImpl(returnOrderMapper, returnDetailMapper, warehouseService);

        doAnswer(invocation -> {
            ReturnOrder order = invocation.getArgument(0);
            if (order.getId() == null) {
                order.setId(++idGenerator);
            }
            orderStore.put(order.getId(), order);
            return 1;
        }).when(returnOrderMapper).insert(any(ReturnOrder.class));

        doAnswer(invocation -> {
            ReturnOrder order = invocation.getArgument(0);
            orderStore.put(order.getId(), order);
            return 1;
        }).when(returnOrderMapper).updateById(any(ReturnOrder.class));

        when(returnOrderMapper.selectById(anyLong()))
                .thenAnswer(invocation -> orderStore.get(invocation.getArgument(0)));

        doAnswer(invocation -> {
            ReturnDetail detail = invocation.getArgument(0);
            if (detail.getId() == null) {
                detail.setId(++idGenerator);
            }
            detailStore.computeIfAbsent(detail.getReturnOrderId(), k -> new ArrayList<>()).add(detail);
            return 1;
        }).when(returnDetailMapper).insert(any(ReturnDetail.class));

        when(returnDetailMapper.selectList(any()))
                .thenAnswer(invocation -> {
                    // 📌 **必须真的按 returnOrderId 过滤**，不能图省事返回全部明细 ——
                    //    返回全部的话，「两单的明细混在一起」这种真缺陷就测不出来，
                    //    而测试仍然全绿 = **假绿**。
                    //
                    // 🔴 **踩到的坑（写这个 mock 时实测）**：
                    //    `LambdaQueryWrapper.getParamNameValuePairs()` 在 `eq()` 之后
                    //    是**空的** —— MP 存的是 lambda，要等 `getSqlSegment()` 才物化成
                    //    `{MPGENVAL1=12345}`。第一版直接读参数表 → 读到 `{}` →
                    //    静默退回「返回全部」→ **测试照样全绿，隔离性一点没验到**。
                    //    （实测探针输出：before getSqlSegment: {} / after: {MPGENVAL1=12345}）
                    //    → 所以必须先调 `getSqlSegment()` 触发物化，顺序与 MP 真实执行一致。
                    Object wrapper = invocation.getArgument(0);
                    Long wantedId = null;
                    if (wrapper instanceof com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper) {
                        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<?> lw =
                                (com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<?>) wrapper;
                        lw.getSqlSegment();
                        Object pairs = lw.getParamNameValuePairs();
                        if (pairs instanceof Map) {
                            for (Object v : ((Map<?, ?>) pairs).values()) {
                                if (v instanceof Long) {
                                    wantedId = (Long) v;
                                }
                            }
                        }
                    }
                    if (wantedId == null) {
                        List<ReturnDetail> all = new ArrayList<>();
                        detailStore.values().forEach(all::addAll);
                        return all;
                    }
                    return new ArrayList<>(detailStore.getOrDefault(wantedId, new ArrayList<>()));
                });

        // 出入库单创建/确认：返回固定 ID，只验证「调没调」
        when(warehouseService.createInboundOrder(any(), any())).thenReturn(9001L);
        when(warehouseService.createOutboundOrder(any(), any())).thenReturn(9002L);
    }

    // ---------------- 辅助 ----------------

    private ReturnOrder seedOrder(String returnType, String partnerName) {
        ReturnOrder order = new ReturnOrder();
        order.setReturnType(returnType);
        order.setWarehouseId(1L);
        order.setPartnerName(partnerName);
        order.setReturnReason("质量问题");
        return order;
    }

    private ReturnDetail seedDetail(Long productId, int qty, Integer originalQty, String price) {
        ReturnDetail detail = new ReturnDetail();
        detail.setProductId(productId);
        detail.setSkuCode("SKU-" + productId);
        detail.setProductName("商品" + productId);
        detail.setQuantity(qty);
        detail.setOriginalQuantity(originalQty);
        detail.setUnitPrice(new BigDecimal(price));
        detail.setLocationCode("A-01");
        return detail;
    }

    // ---------------- 创建 ----------------

    @Test
    @DisplayName("创建销售退货：金额由服务层算，状态 APPLIED，往来单位默认客户")
    public void testCreateSalesReturn() {
        ReturnOrder order = seedOrder("SALES", "ACME 客户");
        List<ReturnDetail> details = List.of(
                seedDetail(1L, 2, 5, "100.00"),
                seedDetail(2L, 3, 10, "50.50"));

        Long id = returnService.createReturnOrder(order, details);
        ReturnOrder created = returnService.getReturnOrder(id);

        assertNotNull(created.getReturnNo(), "退货单号必须自动生成");
        assertEquals(ReturnStatus.APPLIED.getCode(), created.getStatus());
        assertEquals(ReturnPartnerType.CUSTOMER.getCode(), created.getPartnerType(),
                "销售退货默认对客户");
        assertEquals(5, created.getTotalQuantity(), "总数量 = 明细之和");
        // 2×100.00 + 3×50.50 = 200.00 + 151.50 = 351.50
        assertEquals(0, new BigDecimal("351.50").compareTo(created.getRefundAmount()),
                "应退金额 = Σ(数量 × 单价)，实际=" + created.getRefundAmount());
        assertEquals(0, BigDecimal.ZERO.compareTo(created.getRefundedAmount()), "已退金额初始为 0");
    }

    @Test
    @DisplayName("创建采购退货：往来单位默认供应商")
    public void testCreatePurchaseReturn() {
        ReturnOrder order = seedOrder("PURCHASE", "供应商 B");
        Long id = returnService.createReturnOrder(order, List.of(seedDetail(1L, 1, 1, "10.00")));
        assertEquals(ReturnPartnerType.SUPPLIER.getCode(),
                returnService.getReturnOrder(id).getPartnerType(), "采购退货默认对供应商");
    }

    @Test
    @DisplayName("创建：明细金额由服务层覆盖，调用方传入的脏值不算数")
    public void testDetailAmountOverwritten() {
        ReturnOrder order = seedOrder("SALES", "ACME");
        ReturnDetail detail = seedDetail(1L, 2, 10, "100.00");
        // 📌 故意塞脏金额 —— 服务层必须按 数量 × 单价 重算
        detail.setRefundAmount(new BigDecimal("1.00"));

        Long id = returnService.createReturnOrder(order, List.of(detail));
        assertEquals(0, new BigDecimal("200.00").compareTo(
                        returnService.getReturnOrder(id).getRefundAmount()),
                "总金额必须由服务层算，调用方传的不算");
    }

    @Test
    @DisplayName("创建：退货数量超过原单数量必须拒绝 —— 否则库里货凭空变多")
    public void testReturnQuantityExceedsOriginalRejected() {
        ReturnOrder order = seedOrder("SALES", "ACME");
        List<ReturnDetail> details = List.of(seedDetail(1L, 10, 5, "100.00"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> returnService.createReturnOrder(order, details));
        assertTrue(ex.getMessage().contains("超过原单数量"), "错误信息要能定位：实际=" + ex.getMessage());
        verify(returnOrderMapper, never()).insert(any(ReturnOrder.class));
    }

    @Test
    @DisplayName("创建：原单数量未知（null/0）时不拦 —— 由审核人判断")
    public void testUnknownOriginalQuantityAllowed() {
        ReturnOrder order = seedOrder("SALES", "ACME");
        assertEquals(1, returnService.createReturnOrder(order,
                List.of(seedDetail(1L, 10, null, "1.00"))) != null ? 1 : 0);

        ReturnOrder order2 = seedOrder("SALES", "ACME");
        returnService.createReturnOrder(order2, List.of(seedDetail(1L, 10, 0, "1.00")));
    }

    @Test
    @DisplayName("创建：必填项缺失必须抛业务异常")
    public void testCreateValidation() {
        assertThrows(BusinessException.class, () -> returnService.createReturnOrder(null, List.of()));
        assertThrows(BusinessException.class, () -> returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of()), "空明细必须拒绝");
        assertThrows(BusinessException.class, () -> returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), null));

        ReturnOrder noWarehouse = seedOrder("SALES", "ACME");
        noWarehouse.setWarehouseId(null);
        assertThrows(BusinessException.class, () -> returnService.createReturnOrder(
                noWarehouse, List.of(seedDetail(1L, 1, 1, "1.00"))));

        ReturnOrder noReason = seedOrder("SALES", "ACME");
        noReason.setReturnReason("  ");
        assertThrows(BusinessException.class, () -> returnService.createReturnOrder(
                noReason, List.of(seedDetail(1L, 1, 1, "1.00"))));

        ReturnOrder badType = seedOrder("REFUND", "ACME");
        assertThrows(BusinessException.class, () -> returnService.createReturnOrder(
                badType, List.of(seedDetail(1L, 1, 1, "1.00"))), "非法退货类型必须拒绝");

        ReturnOrder zeroQty = seedOrder("SALES", "ACME");
        assertThrows(BusinessException.class, () -> returnService.createReturnOrder(
                zeroQty, List.of(seedDetail(1L, 0, 5, "1.00"))), "数量为 0 必须拒绝");
    }

    @Test
    @DisplayName("创建：退货类型大小写归一化并写回（否则小写落库查不出来）")
    public void testReturnTypeNormalized() {
        ReturnOrder order = seedOrder("sales", "ACME");
        Long id = returnService.createReturnOrder(order, List.of(seedDetail(1L, 1, 1, "1.00")));
        assertEquals("SALES", returnService.getReturnOrder(id).getReturnType(),
                "归一化后的值必须写回实体");
    }

    @Test
    @DisplayName("创建：商品状况归一化，缺省 GOOD")
    public void testItemConditionNormalized() {
        ReturnOrder order = seedOrder("SALES", "ACME");
        ReturnDetail detail = seedDetail(1L, 1, 1, "1.00");
        detail.setItemCondition("damaged");

        returnService.createReturnOrder(order, List.of(detail));
        assertEquals(ItemCondition.DAMAGED.getCode(), detail.getItemCondition());

        ReturnDetail noCondition = seedDetail(2L, 1, 1, "1.00");
        returnService.createReturnOrder(seedOrder("SALES", "ACME"), List.of(noCondition));
        assertEquals(ItemCondition.GOOD.getCode(), noCondition.getItemCondition());
    }

    // ---------------- 状态流转 ----------------

    @Test
    @DisplayName("审核通过：状态转 APPROVED，且**绝不动库存**")
    public void testApproveDoesNotTouchInventory() {
        ReturnOrder order = seedOrder("SALES", "ACME");
        Long id = returnService.createReturnOrder(order, List.of(seedDetail(1L, 2, 5, "100.00")));

        returnService.approveReturnOrder(id, "张三");

        ReturnOrder approved = returnService.getReturnOrder(id);
        assertEquals(ReturnStatus.APPROVED.getCode(), approved.getStatus());
        assertEquals("张三", approved.getApprovedBy());
        assertNotNull(approved.getApprovedTime());

        // 📌 核心断言：审核阶段绝不能碰出入库
        verify(warehouseService, never()).createInboundOrder(any(), any());
        verify(warehouseService, never()).createOutboundOrder(any(), any());
        verify(warehouseService, never()).confirmInbound(anyLong(), any());
        verify(warehouseService, never()).confirmOutbound(anyLong());
    }

    @Test
    @DisplayName("审核：非 APPLIED 状态必须拒绝；审核人必填")
    public void testApproveGuards() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 1, 1, "1.00")));
        assertThrows(BusinessException.class,
                () -> returnService.approveReturnOrder(id, "  "), "审核人不能为空");

        returnService.approveReturnOrder(id, "张三");
        assertThrows(BusinessException.class,
                () -> returnService.approveReturnOrder(id, "李四"), "已审核的不能再审核");
    }

    @Test
    @DisplayName("驳回：必须填原因，状态转 REJECTED（终态）")
    public void testReject() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 1, 1, "1.00")));

        assertThrows(BusinessException.class,
                () -> returnService.rejectReturnOrder(id, "张三", "  "), "驳回原因必填");

        returnService.rejectReturnOrder(id, "张三", "超出退货期限");
        ReturnOrder rejected = returnService.getReturnOrder(id);
        assertEquals(ReturnStatus.REJECTED.getCode(), rejected.getStatus());
        assertEquals("超出退货期限", rejected.getRejectReason());

        // 终态：不能再审核
        assertThrows(BusinessException.class, () -> returnService.approveReturnOrder(id, "李四"));
    }

    @Test
    @DisplayName("销售退货收发货：生成入库单并**必须 confirm**（否则库存不会真增加）")
    public void testSalesReturnReceive() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 2, 5, "100.00")));
        returnService.approveReturnOrder(id, "张三");

        Long generatedId = returnService.receiveOrShipReturn(id);

        assertEquals(9001L, generatedId);
        ReturnOrder order = returnService.getReturnOrder(id);
        assertEquals(ReturnStatus.RECEIVED.getCode(), order.getStatus());
        assertEquals(9001L, order.getGeneratedInboundId());

        // 📌 只 create 不 confirm → 库存不会变，单据却显示「已收货」
        verify(warehouseService).createInboundOrder(any(InboundOrder.class), any());
        verify(warehouseService).confirmInbound(anyLong(), any());
        verify(warehouseService, never()).createOutboundOrder(any(), any());
    }

    @Test
    @DisplayName("采购退货收发货：生成出库单并**必须 confirm**（否则库存不会真减少）")
    public void testPurchaseReturnShip() {
        Long id = returnService.createReturnOrder(
                seedOrder("PURCHASE", "供应商 B"), List.of(seedDetail(1L, 2, 5, "100.00")));
        returnService.approveReturnOrder(id, "张三");

        Long generatedId = returnService.receiveOrShipReturn(id);

        assertEquals(9002L, generatedId);
        ReturnOrder order = returnService.getReturnOrder(id);
        assertEquals(ReturnStatus.SHIPPED.getCode(), order.getStatus());
        assertEquals(9002L, order.getGeneratedOutboundId());

        verify(warehouseService).createOutboundOrder(any(OutboundOrder.class), any());
        verify(warehouseService).confirmOutbound(anyLong());
        verify(warehouseService, never()).createInboundOrder(any(), any());
    }

    @Test
    @DisplayName("收发货：生成的出入库单类型必须是 RETURN（否则退货从库存报表里消失）")
    public void testGeneratedOrderTypeIsReturn() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 1, 1, "1.00")));
        returnService.approveReturnOrder(id, "张三");
        returnService.receiveOrShipReturn(id);

        org.mockito.ArgumentCaptor<InboundOrder> captor =
                org.mockito.ArgumentCaptor.forClass(InboundOrder.class);
        verify(warehouseService).createInboundOrder(captor.capture(), any());
        assertEquals(InboundType.RETURN.getCode(), captor.getValue().getInboundType(),
                "入库类型必须是 RETURN —— 否则按类型分组的库存报表会漏掉退货");
    }

    @Test
    @DisplayName("收发货：未审核不能收发货")
    public void testReceiveRequiresApproval() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 1, 1, "1.00")));
        assertThrows(BusinessException.class, () -> returnService.receiveOrShipReturn(id));
    }

    // ---------------- 退款 ----------------

    @Test
    @DisplayName("退款：可分多次，累计到应退金额为止")
    public void testPartialRefunds() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 10, 20, "100.00")));
        returnService.approveReturnOrder(id, "张三");
        returnService.receiveOrShipReturn(id);

        returnService.recordRefund(id, new BigDecimal("300.00"), "首笔");
        assertEquals(0, new BigDecimal("300.00").compareTo(
                returnService.getReturnOrder(id).getRefundedAmount()));

        returnService.recordRefund(id, new BigDecimal("700.00"), "尾款");
        assertEquals(0, new BigDecimal("1000.00").compareTo(
                returnService.getReturnOrder(id).getRefundedAmount()));
    }

    @Test
    @DisplayName("退款：超退必须拒绝 —— 超退等于白送钱且没有单据能对上")
    public void testOverRefundRejected() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 1, 5, "100.00")));
        returnService.approveReturnOrder(id, "张三");
        returnService.receiveOrShipReturn(id);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> returnService.recordRefund(id, new BigDecimal("200.00"), null));
        assertTrue(ex.getMessage().contains("超过剩余应退金额"), "错误信息要能定位：实际=" + ex.getMessage());
        assertEquals(0, BigDecimal.ZERO.compareTo(
                returnService.getReturnOrder(id).getRefundedAmount()), "拒绝后已退金额不能被改");
    }

    @Test
    @DisplayName("退款：没收到货不能先退钱 —— 审核阶段退款等于白送")
    public void testRefundBeforeReceiveRejected() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 1, 5, "100.00")));
        returnService.approveReturnOrder(id, "张三");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> returnService.recordRefund(id, new BigDecimal("10.00"), null));
        assertTrue(ex.getMessage().contains("已收货"), "错误信息要能定位：实际=" + ex.getMessage());
    }

    @Test
    @DisplayName("退款：金额必须大于 0")
    public void testRefundAmountValidation() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 1, 5, "100.00")));
        returnService.approveReturnOrder(id, "张三");
        returnService.receiveOrShipReturn(id);

        assertThrows(BusinessException.class, () -> returnService.recordRefund(id, null, null));
        assertThrows(BusinessException.class, () -> returnService.recordRefund(id, BigDecimal.ZERO, null));
        assertThrows(BusinessException.class, () -> returnService.recordRefund(id, new BigDecimal("-1"), null));
    }

    // ---------------- 完成 ----------------

    @Test
    @DisplayName("完成：款项未结清不许完成 —— 这是留「收了货没退钱」清单的唯一办法")
    public void testCompleteRequiresFullRefund() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 10, 20, "100.00")));
        returnService.approveReturnOrder(id, "张三");
        returnService.receiveOrShipReturn(id);
        returnService.recordRefund(id, new BigDecimal("300.00"), null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> returnService.completeReturnOrder(id));
        assertTrue(ex.getMessage().contains("700.00"), "错误信息要带剩余金额：实际=" + ex.getMessage());
        assertEquals(ReturnStatus.RECEIVED.getCode(), returnService.getReturnOrder(id).getStatus());
    }

    @Test
    @DisplayName("完成：结清后转 COMPLETED")
    public void testComplete() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 1, 5, "100.00")));
        returnService.approveReturnOrder(id, "张三");
        returnService.receiveOrShipReturn(id);
        returnService.recordRefund(id, new BigDecimal("100.00"), null);

        returnService.completeReturnOrder(id);

        ReturnOrder order = returnService.getReturnOrder(id);
        assertEquals(ReturnStatus.COMPLETED.getCode(), order.getStatus());
        assertNotNull(order.getCompletedTime());
    }

    @Test
    @DisplayName("完成：没收发货不能直接完成")
    public void testCompleteRequiresReceive() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 1, 5, "100.00")));
        returnService.approveReturnOrder(id, "张三");
        assertThrows(BusinessException.class, () -> returnService.completeReturnOrder(id));
    }

    // ---------------- 取消 ----------------

    @Test
    @DisplayName("取消：已收发货不能取消 —— 库存已经动了")
    public void testCancelAfterReceiveRejected() {
        Long id = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 1, 5, "100.00")));
        returnService.approveReturnOrder(id, "张三");
        returnService.receiveOrShipReturn(id);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> returnService.cancelReturnOrder(id, "客户反悔"));
        assertTrue(ex.getMessage().contains("库存已变动"), "错误信息要能定位：实际=" + ex.getMessage());
    }

    @Test
    @DisplayName("取消：已申请 / 已审核可以取消")
    public void testCancel() {
        Long applied = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 1, 5, "100.00")));
        returnService.cancelReturnOrder(applied, "客户取消");
        assertEquals(ReturnStatus.CANCELLED.getCode(), returnService.getReturnOrder(applied).getStatus());

        Long approved = returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(seedDetail(1L, 1, 5, "100.00")));
        returnService.approveReturnOrder(approved, "张三");
        returnService.cancelReturnOrder(approved, "仓库没货");
        assertEquals(ReturnStatus.CANCELLED.getCode(), returnService.getReturnOrder(approved).getStatus());
    }

    // ---------------- 查询 ----------------

    @Test
    @DisplayName("查询：单据不存在必须抛业务异常而不是 NPE")
    public void testOrderNotFound() {
        assertThrows(BusinessException.class, () -> returnService.approveReturnOrder(999L, "张三"));
        assertThrows(BusinessException.class, () -> returnService.receiveOrShipReturn(999L));
        assertThrows(BusinessException.class, () -> returnService.completeReturnOrder(999L));
        assertThrows(BusinessException.class, () -> returnService.cancelReturnOrder(999L, "x"));
        assertThrows(BusinessException.class, () -> returnService.recordRefund(999L, BigDecimal.ONE, null));
        assertThrows(BusinessException.class, () -> returnService.approveReturnOrder(null, "张三"));
    }

    @Test
    @DisplayName("查询：非法状态过滤值必须拒绝（不能静默返回全部）")
    public void testListWithBadStatus() {
        assertThrows(BusinessException.class,
                () -> returnService.listReturnOrders(null, null, "NOT_A_STATUS", 1, 20));
        assertThrows(BusinessException.class,
                () -> returnService.listReturnOrders(null, "NOT_A_TYPE", null, 1, 20));
    }

    @Test
    @DisplayName("查询：单据号不存在的 getReturnOrder 返回 null（与已有出入库单一致）")
    public void testGetNonExistentReturnsNull() {
        assertNull(returnService.getReturnOrder(999L));
    }

    // ---------------- 明细金额 ----------------

    @Test
    @DisplayName("明细金额：unitPrice 缺失必须拒绝（否则金额算成 0，退款环节对不上）")
    public void testMissingUnitPriceRejected() {
        ReturnDetail detail = seedDetail(1L, 2, 5, "100.00");
        detail.setUnitPrice(null);
        assertThrows(BusinessException.class, () -> returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(detail)));
    }

    @Test
    @DisplayName("明细金额：负单价必须拒绝")
    public void testNegativeUnitPriceRejected() {
        ReturnDetail detail = seedDetail(1L, 2, 5, "-1.00");
        assertThrows(BusinessException.class, () -> returnService.createReturnOrder(
                seedOrder("SALES", "ACME"), List.of(detail)));
    }

    // ---------------- 明细隔离（防假绿） ----------------

    @Test
    @DisplayName("明细隔离：收发货只取本单明细，不能把别单的明细混进来")
    public void testDetailsIsolatedBetweenOrders() {
        // 单 A：1 件 × 100
        Long idA = returnService.createReturnOrder(
                seedOrder("SALES", "客户A"), List.of(seedDetail(1L, 1, 10, "100.00")));
        // 单 B：5 件 × 200（故意做大，混进来会一眼看出来）
        Long idB = returnService.createReturnOrder(
                seedOrder("SALES", "客户B"), List.of(seedDetail(2L, 5, 10, "200.00")));

        List<ReturnDetail> detailsA = returnService.getReturnDetails(idA);
        List<ReturnDetail> detailsB = returnService.getReturnDetails(idB);

        assertEquals(1, detailsA.size(), "单 A 只能看到自己的 1 条明细，实际=" + detailsA.size());
        assertEquals(1, detailsB.size(), "单 B 只能看到自己的 1 条明细，实际=" + detailsB.size());
        assertEquals(1L, detailsA.get(0).getProductId(), "单 A 的明细必须是商品 1");
        assertEquals(2L, detailsB.get(0).getProductId(), "单 B 的明细必须是商品 2");
    }

    @Test
    @DisplayName("明细隔离：收发货生成的入库单只能包含本单明细")
    public void testGeneratedInboundOnlyContainsOwnDetails() {
        Long idA = returnService.createReturnOrder(
                seedOrder("SALES", "客户A"), List.of(seedDetail(1L, 2, 10, "100.00")));
        returnService.createReturnOrder(
                seedOrder("SALES", "客户B"), List.of(seedDetail(2L, 9, 10, "200.00")));

        returnService.approveReturnOrder(idA, "张三");
        returnService.receiveOrShipReturn(idA);

        org.mockito.ArgumentCaptor<List<InboundDetail>> captor =
                org.mockito.ArgumentCaptor.forClass(List.class);
        verify(warehouseService).createInboundOrder(any(), captor.capture());

        List<InboundDetail> generated = captor.getValue();
        assertEquals(1, generated.size(), "只应包含单 A 的 1 条明细，实际=" + generated.size());
        assertEquals(1L, generated.get(0).getProductId(), "必须是单 A 的商品 1");
        assertEquals(2, generated.get(0).getQuantity(), "必须是单 A 的 2 件，不能混入单 B 的 9 件");
    }
}
