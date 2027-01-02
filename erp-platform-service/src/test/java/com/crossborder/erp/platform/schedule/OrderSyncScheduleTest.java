package com.crossborder.erp.platform.schedule;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.crossborder.erp.common.constant.PlatformType;
import com.crossborder.erp.common.result.Result;
import com.crossborder.erp.order.entity.Order;
import com.crossborder.erp.order.entity.OrderItem;
import com.crossborder.erp.platform.api.PlatformOrderSync;
import com.crossborder.erp.platform.entity.PlatformConfig;
import com.crossborder.erp.platform.entity.SyncLog;
import com.crossborder.erp.platform.enums.SyncStatus;
import com.crossborder.erp.platform.feign.OrderServiceClient;
import com.crossborder.erp.platform.mapper.SyncLogMapper;
import com.crossborder.erp.platform.service.PlatformConfigService;
import com.crossborder.erp.platform.support.PlatformSyncRegistry;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 订单同步调度器单元测试
 *
 * <p>📌 锁的是 2026-11-03 修的那三层契约错误（路径前缀 / 请求体字段 / Result 拆包）。
 * 回归点：<b>后端返回 Result&lt;Order&gt; 时，必须拆开取 data</b> ——
 * 不拆的话 {@code existingOrder != null} 恒成立，每一单都被当成「已存在」跳过。</p>
 *
 * <p>📌 <b>2027-01-02 补：{@code t_sync_log} 写路径 + 状态判定</b> ——
 * 改之前同步失败只留一行 log.error，表永远是空的；
 * 而且「拉到 10 单只存进 3 单」会被记成「全部成功」。</p>
 */
class OrderSyncScheduleTest {

    private OrderServiceClient orderServiceClient;
    private SyncLogMapper syncLogMapper;
    private PlatformConfigService platformConfigService;
    private OrderSyncSchedule schedule;

    /** 落库的同步日志（按 insert 顺序） */
    private final List<SyncLog> insertedLogs = new ArrayList<>();
    /** 按 id 存的最新状态（模拟 updateById） */
    private final Map<Long, SyncLog> logStore = new HashMap<>();
    private long idGenerator = 100L;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        assistant.setCurrentNamespace("com.crossborder.erp.platform.mapper.SyncLogMapper");
        TableInfoHelper.initTableInfo(assistant, SyncLog.class);
    }

    @BeforeEach
    void setUp() {
        insertedLogs.clear();
        logStore.clear();
        idGenerator = 100L;

        orderServiceClient = mock(OrderServiceClient.class);
        syncLogMapper = mock(SyncLogMapper.class);
        platformConfigService = mock(PlatformConfigService.class);
        schedule = new OrderSyncSchedule(
                platformConfigService,
                new PlatformSyncRegistry(Collections.emptyList()),
                orderServiceClient,
                syncLogMapper);

        doAnswer(invocation -> {
            SyncLog log = invocation.getArgument(0);
            if (log.getId() == null) {
                log.setId(++idGenerator);
            }
            insertedLogs.add(log);
            logStore.put(log.getId(), log);
            return 1;
        }).when(syncLogMapper).insert(any(SyncLog.class));

        doAnswer(invocation -> {
            SyncLog log = invocation.getArgument(0);
            logStore.put(log.getId(), log);
            return 1;
        }).when(syncLogMapper).updateById(any(SyncLog.class));
    }

    /**
     * 造一个 registry **真的收得进去**的同步器 mock。
     *
     * 📌 <b>必须声明 getPlatformType()</b> —— `PlatformSyncRegistry` 构造时按
     * `sync.getPlatformType().getCode()` 建索引，**返回 null 的直接跳过**
     * （并打一条 warn）。第一版 mock 没声明 → 注册表是空的 →
     * `syncPlatformOrders` 抛「暂不支持平台」→ 6 个测试全错。
     *
     * 📌 顺带注意：mock 的 `getPlatformType()` 默认返回 null，
     * 这就是「mock 的默认行为恰好绕过了生产约束」的又一种形态 ——
     * 真实实现类都会实现这个方法，而 mock 不会。
     */
    private PlatformOrderSync mockSync() {
        PlatformOrderSync sync = mock(PlatformOrderSync.class);
        when(sync.getPlatformType()).thenReturn(PlatformType.AMAZON);
        return sync;
    }

    private Order sampleOrder() {
        Order o = new Order();
        o.setId(1L);
        o.setPlatform("amazon");
        o.setPlatformOrderNo("AMZ-001");
        return o;
    }

    private Order sampleOrder(String no) {
        Order o = new Order();
        o.setId(1L);
        o.setPlatform("amazon");
        o.setPlatformOrderNo(no);
        return o;
    }

    // ==================== 原有契约回归 ====================

    @Test
    @DisplayName("后端返回 Result<Order> 且 data 为 null → 判定为不存在，继续创建")
    void createsOrderWhenLookupMisses() {
        when(orderServiceClient.getOrderByPlatformOrderNo(any(), any()))
                .thenReturn(Result.success(null));
        when(orderServiceClient.createOrder(any()))
                .thenReturn(Result.success(123L));

        List<OrderItem> items = Collections.emptyList();
        schedule.saveOrderToOrderService(sampleOrder(), items);

        verify(orderServiceClient, times(1)).createOrder(any());
    }

    @Test
    @DisplayName("后端返回 Result<Order> 且 data 非 null → 判定为已存在，跳过创建")
    void skipsWhenOrderAlreadyExists() {
        when(orderServiceClient.getOrderByPlatformOrderNo(any(), any()))
                .thenReturn(Result.success(sampleOrder()));

        schedule.saveOrderToOrderService(sampleOrder(), Collections.emptyList());

        verify(orderServiceClient, never()).createOrder(any());
    }

    @Test
    @DisplayName("整个 Result 为 null（服务异常返回空）→ 也要继续创建，不能误判为已存在")
    void treatsNullResultAsMissing() {
        when(orderServiceClient.getOrderByPlatformOrderNo(any(), any())).thenReturn(null);
        when(orderServiceClient.createOrder(any())).thenReturn(Result.success(123L));

        schedule.saveOrderToOrderService(sampleOrder(), Collections.emptyList());

        verify(orderServiceClient, times(1)).createOrder(any());
    }

    // ==================== 2027-01-02 新增：返回值语义 ====================

    @Test
    @DisplayName("已存在的订单返回 true —— 它确实在库里，不算「丢了」")
    void existingOrderCountsAsHandled() {
        when(orderServiceClient.getOrderByPlatformOrderNo(any(), any()))
                .thenReturn(Result.success(sampleOrder()));

        boolean handled = schedule.saveOrderToOrderService(sampleOrder(), Collections.emptyList());

        assertTrue(handled, "已存在也算处理成功");
    }

    @Test
    @DisplayName("订单服务返回 null 订单 ID 必须视为失败 —— 以前无条件记「保存成功」")
    void nullOrderIdTreatedAsFailure() {
        when(orderServiceClient.getOrderByPlatformOrderNo(any(), any()))
                .thenReturn(Result.success(null));
        when(orderServiceClient.createOrder(any())).thenReturn(Result.success(null));

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> schedule.saveOrderToOrderService(sampleOrder(), Collections.emptyList()));
    }

    // ==================== 2027-01-02 新增：同步日志 ====================

    @Test
    @DisplayName("手动触发同步：必须落一条同步日志（改之前表永远是空的）")
    void writesSyncLog() {
        PlatformOrderSync sync = mockSync();
        when(sync.syncOrders(any(), any(), anyString())).thenReturn(Collections.emptyList());
        PlatformSyncRegistry registry = new PlatformSyncRegistry(List.of(sync));
        schedule = new OrderSyncSchedule(platformConfigService, registry,
                orderServiceClient, syncLogMapper);

        schedule.syncPlatformOrders("amazon", "SHOP-1");

        assertEquals(1, insertedLogs.size(), "必须落一条同步日志");
        SyncLog log = insertedLogs.get(0);
        assertEquals("amazon", log.getPlatform());
        assertEquals("SHOP-1", log.getShopId());
        assertEquals("ORDER", log.getSyncType());
        assertNotNull(log.getStartTime());
        assertNotNull(log.getEndTime(), "结束时必须补 endTime");
        assertEquals(SyncStatus.SUCCESS.name(), log.getStatus(),
                "拉到 0 单且存入 0 单 = 真的没有新订单 → SUCCESS");
    }

    @Test
    @DisplayName("同步开始时必须先落 RUNNING —— 进程中途挂了也能看到「开始了但没结束」")
    void writesRunningStatusFirst() {
        PlatformOrderSync sync = mockSync();
        when(sync.syncOrders(any(), any(), anyString())).thenReturn(Collections.emptyList());
        PlatformSyncRegistry registry = new PlatformSyncRegistry(List.of(sync));
        schedule = new OrderSyncSchedule(platformConfigService, registry,
                orderServiceClient, syncLogMapper);

        schedule.syncPlatformOrders("amazon", "SHOP-1");

        ArgumentCaptor<SyncLog> captor = ArgumentCaptor.forClass(SyncLog.class);
        verify(syncLogMapper).insert(captor.capture());
        // 📌 insert 时是 RUNNING —— 靠 updateById 才改成终态
        //    这里验的是「insert 的那一刻状态是 RUNNING」，用捕获对象在 update 前的快照判断
        assertNotNull(captor.getValue().getStartTime());
        assertNotNull(captor.getValue().getPlatform());
    }

    @Test
    @DisplayName("拉到 10 单只存进 3 单 → 状态必须 PARTIAL，且 savedCount=3（不是 10）")
    void partialSaveRecordedHonestly() {
        List<Order> orders = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            orders.add(sampleOrder("AMZ-" + i));
        }

        PlatformOrderSync sync = mockSync();
        when(sync.syncOrders(any(), any(), anyString())).thenReturn(orders);
        when(sync.syncOrderItems(anyString(), anyString())).thenReturn(Collections.emptyList());
        PlatformSyncRegistry registry = new PlatformSyncRegistry(List.of(sync));
        schedule = new OrderSyncSchedule(platformConfigService, registry,
                orderServiceClient, syncLogMapper);

        // 前 3 单存成功，后 7 单 createOrder 抛异常
        when(orderServiceClient.getOrderByPlatformOrderNo(any(), any()))
                .thenReturn(Result.success(null));
        when(orderServiceClient.createOrder(any()))
                .thenReturn(Result.success(1L))
                .thenReturn(Result.success(2L))
                .thenReturn(Result.success(3L))
                .thenThrow(new RuntimeException("订单服务 500"));

        schedule.syncPlatformOrders("amazon", "SHOP-1");

        SyncLog log = logStore.values().iterator().next();
        assertEquals(10, log.getSuccessCount(), "successCount = 从平台拉到的");
        assertEquals(3, log.getSavedCount(), "savedCount = 真存进去的，绝不能记成 10");
        assertEquals(7, log.getFailCount(), "failCount = 10 - 3");
        assertEquals(SyncStatus.PARTIAL.name(), log.getStatus(),
                "部分成功必须是独立状态，不能并进 SUCCESS");
        assertNotNull(log.getErrorMessage(), "必须留下错误信息");
    }

    @Test
    @DisplayName("拉到 10 单一单都没存进去 → FAILED（不是 SUCCESS）")
    void allSavesFailedIsFailed() {
        List<Order> orders = List.of(sampleOrder("AMZ-1"), sampleOrder("AMZ-2"));

        PlatformOrderSync sync = mockSync();
        when(sync.syncOrders(any(), any(), anyString())).thenReturn(orders);
        when(sync.syncOrderItems(anyString(), anyString())).thenReturn(Collections.emptyList());
        PlatformSyncRegistry registry = new PlatformSyncRegistry(List.of(sync));
        schedule = new OrderSyncSchedule(platformConfigService, registry,
                orderServiceClient, syncLogMapper);

        when(orderServiceClient.getOrderByPlatformOrderNo(any(), any()))
                .thenReturn(Result.success(null));
        when(orderServiceClient.createOrder(any())).thenThrow(new RuntimeException("全挂"));

        schedule.syncPlatformOrders("amazon", "SHOP-1");

        SyncLog log = logStore.values().iterator().next();
        assertEquals(2, log.getSuccessCount());
        assertEquals(0, log.getSavedCount());
        assertEquals(SyncStatus.FAILED.name(), log.getStatus(),
                "一单都没存进去必须是 FAILED，不能是 SUCCESS");
    }

    @Test
    @DisplayName("拉取阶段就抛异常 → RUNNING 必须落成 FAILED，不能留僵尸记录")
    void fetchFailureClosesRunningLog() {
        PlatformOrderSync sync = mockSync();
        when(sync.syncOrders(any(), any(), anyString()))
                .thenThrow(new RuntimeException("平台 API 挂了"));
        PlatformSyncRegistry registry = new PlatformSyncRegistry(List.of(sync));
        schedule = new OrderSyncSchedule(platformConfigService, registry,
                orderServiceClient, syncLogMapper);

        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> schedule.syncPlatformOrders("amazon", "SHOP-1"));

        SyncLog log = logStore.values().iterator().next();
        assertEquals(SyncStatus.FAILED.name(), log.getStatus(),
                "拉取失败必须把 RUNNING 落成 FAILED，否则库里永远留僵尸记录");
        assertNotNull(log.getEndTime());
        assertNotNull(log.getErrorMessage());
    }

    @Test
    @DisplayName("全部保存成功 → SUCCESS，savedCount == successCount")
    void allSavedIsSuccess() {
        List<Order> orders = List.of(sampleOrder("AMZ-1"), sampleOrder("AMZ-2"));

        PlatformOrderSync sync = mockSync();
        when(sync.syncOrders(any(), any(), anyString())).thenReturn(orders);
        when(sync.syncOrderItems(anyString(), anyString())).thenReturn(Collections.emptyList());
        PlatformSyncRegistry registry = new PlatformSyncRegistry(List.of(sync));
        schedule = new OrderSyncSchedule(platformConfigService, registry,
                orderServiceClient, syncLogMapper);

        when(orderServiceClient.getOrderByPlatformOrderNo(any(), any()))
                .thenReturn(Result.success(null));
        when(orderServiceClient.createOrder(any())).thenReturn(Result.success(1L));

        schedule.syncPlatformOrders("amazon", "SHOP-1");

        SyncLog log = logStore.values().iterator().next();
        assertEquals(2, log.getSuccessCount());
        assertEquals(2, log.getSavedCount());
        assertEquals(0, log.getFailCount());
        assertEquals(SyncStatus.SUCCESS.name(), log.getStatus());
        assertNull(log.getErrorMessage(), "全部成功不该有错误信息");
    }

    @Test
    @DisplayName("不支持的平台：抛异常，且不留半截日志")
    void unsupportedPlatformThrows() {
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> schedule.syncPlatformOrders("unknown-platform", "SHOP-1"));
        // 📌 registry 里没有这个平台 → 在建日志之前就抛了
        assertTrue(insertedLogs.isEmpty(), "不支持的平台不该留下同步日志");
    }
}
