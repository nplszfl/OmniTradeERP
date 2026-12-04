package com.crossborder.inventoryprediction.service.impl;

import com.crossborder.inventoryprediction.dto.InventoryTurnoverVO;
import com.crossborder.inventoryprediction.entity.Inventory;
import com.crossborder.inventoryprediction.entity.InventoryTurnover;
import com.crossborder.inventoryprediction.entity.SalesHistory;
import com.crossborder.inventoryprediction.repository.InventoryRepository;
import com.crossborder.inventoryprediction.repository.InventoryTurnoverRepository;
import com.crossborder.inventoryprediction.repository.SalesHistoryRepository;
import com.crossborder.inventoryprediction.service.InventoryTurnoverService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 库存周转率写路径单元测试
 *
 * <p>📌 重点验证：{@code inventory_turnover} 表<b>从建库起就存在</b>，
 * 却<b>没有任何一行代码往里写</b> → 表永远是空的 →
 * 读它的报表恒为空白，而 {@code GET /turnover} 接口看上去完全正常。
 * 现在补了写路径，就要证明：</p>
 * <ol>
 *   <li>周转率<b>真的被写进</b> {@code inventory_turnover}；</li>
 *   <li>周转率是「总销量 / 平均库存」，且库存取自<b>库存表</b>不是写死的数；</li>
 *   <li>同产品同区间重跑是<b>更新</b>而不是插第二行（唯一键 {@code uk_product_period}）；</li>
 *   <li>没有销售历史 → <b>不写行</b>（不编造「周转率为 0」），而不是造一批零行；</li>
 *   <li>库存表没有产品 → 如实记「无可计算对象」，不编数字。</li>
 * </ol>
 */
@DisplayName("InventoryTurnoverService 写路径单元测试")
class InventoryTurnoverServiceImplTest {

    /** 📌 **固定时钟**：统计区间是「最近 N 天」→ 用 now() 会让测试随日历漂移
     *  （第 35 / 84 道闸门查的那类时间炸弹）→ 注入固定时钟让结果可复现。 */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);
    private static final Clock FIXED_CLOCK =
            Clock.fixed(TODAY.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    private InventoryRepository inventoryRepository;
    private SalesHistoryRepository salesHistoryRepository;
    private InventoryTurnoverRepository turnoverRepository;
    private InventoryTurnoverServiceImpl service;

    @BeforeEach
    void setUp() {
        inventoryRepository = mock(InventoryRepository.class);
        salesHistoryRepository = mock(SalesHistoryRepository.class);
        turnoverRepository = mock(InventoryTurnoverRepository.class);
        service = new InventoryTurnoverServiceImpl(
                inventoryRepository, salesHistoryRepository, turnoverRepository, FIXED_CLOCK);
        when(turnoverRepository.findByProductIdAndStartDateAndEndDate(any(), any(), any()))
                .thenReturn(Optional.empty());
    }

    private Inventory inventoryOf(Long productId, int qty) {
        Inventory inv = new Inventory();
        inv.setProductId(productId);
        inv.setQuantity(qty);
        return inv;
    }

    private SalesHistory historyOf(Long productId, LocalDate date, int qty, double amount) {
        SalesHistory h = new SalesHistory();
        h.setProductId(productId);
        h.setSalesDate(date);
        h.setSalesQuantity(qty);
        h.setSalesAmount(BigDecimal.valueOf(amount));
        return h;
    }

    @Test
    @DisplayName("受监控产品来自库存表，而不是写死的 ID 列表")
    void monitoredProductsComeFromInventoryTable() {
        when(inventoryRepository.findAll()).thenReturn(List.of(inventoryOf(7L, 10), inventoryOf(8L, 5)));

        InventoryTurnoverService.TurnoverRoundResult result = service.calculateAndPersistTurnover(30);

        assertEquals(2, result.getMonitoredProducts());
    }

    @Test
    @DisplayName("周转率真的写进 inventory_turnover（这正是这张表从前永远为空的原因）")
    void turnoverIsActuallyPersisted() {
        when(inventoryRepository.findAll()).thenReturn(List.of(inventoryOf(1L, 100)));
        when(inventoryRepository.findByProductId(1L)).thenReturn(List.of(inventoryOf(1L, 100)));
        when(salesHistoryRepository.findRecentSales(any(), any())).thenReturn(List.of(
                historyOf(1L, TODAY.minusDays(2), 10, 100.0),
                historyOf(1L, TODAY.minusDays(1), 20, 200.0)));

        InventoryTurnoverService.TurnoverRoundResult result = service.calculateAndPersistTurnover(30);

        ArgumentCaptor<InventoryTurnover> captor = ArgumentCaptor.forClass(InventoryTurnover.class);
        verify(turnoverRepository, times(1)).save(captor.capture());
        InventoryTurnover saved = captor.getValue();

        assertEquals(1L, saved.getProductId());
        assertEquals(30, saved.getCalculationPeriodDays());
        // 周转率 = 总销量(30) / 平均库存(100) = 0.3
        assertEquals(new BigDecimal("0.3000"), saved.getTurnoverRate());
        assertEquals(new BigDecimal("100.00"), saved.getAvgInventory());
        assertEquals(30L, saved.getTotalSalesQuantity());
        assertEquals(new BigDecimal("300.00"), saved.getTotalSalesAmount());
        // 库存天数 = 平均库存(100) / 日均销量(15) = 6.67 → 7
        assertEquals(7, saved.getInventoryDays());
        // 区间 = 最近 30 天，含今天
        assertEquals(TODAY.minusDays(29), saved.getStartDate());
        assertEquals(TODAY, saved.getEndDate());
        assertNotNull(saved.getCreateTime());

        assertEquals(1, result.getTurnoverRows());
        assertEquals(0, result.getProductsWithoutHistory());
    }

    @Test
    @DisplayName("平均库存取自库存表，不是写死的数（库存为 0 → 周转率为 0，不抛异常）")
    void avgInventoryComesFromInventoryTable() {
        when(inventoryRepository.findAll()).thenReturn(List.of(inventoryOf(1L, 0)));
        when(inventoryRepository.findByProductId(1L)).thenReturn(List.of(inventoryOf(1L, 0)));
        when(salesHistoryRepository.findRecentSales(any(), any()))
                .thenReturn(List.of(historyOf(1L, TODAY, 5, 50.0)));

        service.calculateAndPersistTurnover(30);

        ArgumentCaptor<InventoryTurnover> captor = ArgumentCaptor.forClass(InventoryTurnover.class);
        verify(turnoverRepository, times(1)).save(captor.capture());
        assertEquals(new BigDecimal("0.0000"), captor.getValue().getTurnoverRate());
        assertEquals(new BigDecimal("0.00"), captor.getValue().getAvgInventory());
    }

    @Test
    @DisplayName("同产品同区间重跑 = 更新，不插第二行（唯一键 uk_product_period）")
    void rerunUpdatesExistingRowInsteadOfInserting() {
        when(inventoryRepository.findAll()).thenReturn(List.of(inventoryOf(1L, 100)));
        when(inventoryRepository.findByProductId(1L)).thenReturn(List.of(inventoryOf(1L, 100)));
        when(salesHistoryRepository.findRecentSales(any(), any()))
                .thenReturn(List.of(historyOf(1L, TODAY, 10, 100.0)));

        InventoryTurnover existing = new InventoryTurnover();
        existing.setId(99L);
        existing.setProductId(1L);
        existing.setStartDate(TODAY.minusDays(29));
        existing.setEndDate(TODAY);
        existing.setTurnoverRate(new BigDecimal("9.9999"));
        when(turnoverRepository.findByProductIdAndStartDateAndEndDate(any(), any(), any()))
                .thenReturn(Optional.of(existing));

        service.calculateAndPersistTurnover(30);

        ArgumentCaptor<InventoryTurnover> captor = ArgumentCaptor.forClass(InventoryTurnover.class);
        verify(turnoverRepository, times(1)).save(captor.capture());
        assertEquals(99L, captor.getValue().getId());            // 复用已有行
        assertEquals(new BigDecimal("0.1000"), captor.getValue().getTurnoverRate()); // 值被刷新
    }

    @Test
    @DisplayName("没有销售历史 → 不写行（不编造「周转率为 0」），并如实计数")
    void noHistoryDoesNotFabricateRows() {
        when(inventoryRepository.findAll()).thenReturn(List.of(inventoryOf(1L, 100)));
        when(salesHistoryRepository.findRecentSales(any(), any())).thenReturn(List.of());

        InventoryTurnoverService.TurnoverRoundResult result = service.calculateAndPersistTurnover(30);

        verify(turnoverRepository, never()).save(any());
        assertEquals(0, result.getTurnoverRows());
        assertEquals(1, result.getProductsWithoutHistory());
    }

    @Test
    @DisplayName("库存表没有任何产品 → 如实记「无可计算对象」，不编数字")
    void noInventoryRecordsIsReportedNotSilentlySkipped() {
        when(inventoryRepository.findAll()).thenReturn(List.of());

        InventoryTurnoverService.TurnoverRoundResult result = service.calculateAndPersistTurnover(30);

        assertEquals(0, result.getMonitoredProducts());
        assertTrue(String.valueOf(result.getSkippedReason()).contains("无可计算对象"));
        verify(turnoverRepository, never()).save(any());
    }

    @Test
    @DisplayName("单个产品失败不拖垮整轮（其余产品照常写行）")
    void singleProductFailureDoesNotBreakTheRound() {
        when(inventoryRepository.findAll()).thenReturn(List.of(inventoryOf(1L, 100), inventoryOf(2L, 50)));
        when(inventoryRepository.findByProductId(1L)).thenReturn(List.of(inventoryOf(1L, 100)));
        when(inventoryRepository.findByProductId(2L)).thenThrow(new RuntimeException("boom"));
        when(salesHistoryRepository.findRecentSales(any(), any()))
                .thenReturn(List.of(historyOf(1L, TODAY, 10, 100.0)));

        InventoryTurnoverService.TurnoverRoundResult result = service.calculateAndPersistTurnover(30);

        assertEquals(1, result.getTurnoverRows());
        verify(turnoverRepository, times(1)).save(any());
    }

    @Test
    @DisplayName("历史查询：读的是**已落库**的行，并按 limit 截断")
    void historyReadsPersistedRows() {
        InventoryTurnover a = new InventoryTurnover();
        a.setId(2L);
        a.setProductId(1L);
        a.setTurnoverRate(new BigDecimal("0.5"));
        InventoryTurnover b = new InventoryTurnover();
        b.setId(1L);
        b.setProductId(1L);
        b.setTurnoverRate(new BigDecimal("0.3"));
        when(turnoverRepository.findByProductIdOrderByEndDateDesc(1L)).thenReturn(List.of(a, b));

        List<InventoryTurnoverVO> list = service.getTurnoverHistory(1L, 1);

        assertEquals(1, list.size());
        assertEquals(2L, list.get(0).getId());
        assertEquals(new BigDecimal("0.5"), list.get(0).getTurnoverRate());
    }

    @Test
    @DisplayName("历史查询：productId 为 null → 返回空列表，不抛异常")
    void historyWithNullProductIdReturnsEmpty() {
        assertTrue(service.getTurnoverHistory(null, 20).isEmpty());
    }
}
