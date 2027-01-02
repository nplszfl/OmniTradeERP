package com.crossborder.erp.platform.schedule;

import com.crossborder.erp.common.exception.PlatformApiException;
import com.crossborder.erp.common.result.Result;
import com.crossborder.erp.order.entity.Order;
import com.crossborder.erp.order.entity.OrderItem;
import com.crossborder.erp.platform.api.PlatformOrderSync;
import com.crossborder.erp.platform.entity.PlatformConfig;
import com.crossborder.erp.platform.entity.SyncLog;
import com.crossborder.erp.platform.enums.SyncStatus;
import com.crossborder.erp.platform.enums.SyncType;
import com.crossborder.erp.platform.feign.OrderServiceClient;
import com.crossborder.erp.platform.mapper.SyncLogMapper;
import com.crossborder.erp.platform.service.PlatformConfigService;
import com.crossborder.erp.platform.support.PlatformSyncRegistry;
import io.micrometer.core.annotation.Timed;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 订单同步调度器（带监控 + 落库同步日志）
 *
 * <p>每 10 分钟从各平台拉一次新订单。</p>
 *
 * <p>📌 <b>2027-01-02 补 {@code t_sync_log} 写路径</b>：改之前同步失败只留一行
 * {@code log.error} —— 日志会滚走，事后无从查起「昨天 14:20 那次同步到底成功了几单、
 * 失败了几单、为什么失败」。而 {@code t_sync_log} 这张表<b>早就存在于
 * {@code database/init.sql}</b>，整个模块却<b>没有实体、没有 Mapper、没有写路径</b>
 * → 表永远是空的。</p>
 *
 * <p>📌 <b>{@code successCount} 与 {@code savedCount} 必须是两个字段</b>：
 * 前者是「从平台拉到的」，后者是「真存进订单服务的」。
 * {@link #saveOrderToOrderService} 里的异常是被 catch 掉的 ——
 * 拉到 10 单只存进 3 单时，如果只记一个数（记 10），
 * 「同步看起来成功、实际数据缺了 7 单」就永远发现不了。</p>
 *
 * @author 火球鼠
 * @since 2026-10-28
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderSyncSchedule {

    private final PlatformConfigService platformConfigService;
    private final PlatformSyncRegistry platformSyncRegistry;
    private final OrderServiceClient orderServiceClient;
    private final SyncLogMapper syncLogMapper;

    /**
     * 每10分钟同步一次订单
     */
    @Scheduled(cron = "0 */10 * * * ?")
    @Timed(value = "sync.orders", description = "定时同步订单", histogram = true)
    public void syncOrders() {
        log.info("开始定时同步订单...");

        List<PlatformConfig> configs = platformConfigService.getAllConfigs();
        List<String> succeeded = new ArrayList<>();
        List<String> failed = new ArrayList<>();

        for (PlatformConfig config : configs) {
            if (config.getStatus() != 1) {
                continue;   // 只同步启用的配置
            }
            // 📌 单个平台失败不能影响其它平台 —— 但必须**记下来**。
            //    以前只打一句「订单同步完成」，看不出哪个平台挂了；
            //    空壳平台返回 0 条时更是「成功但 0 条」，完全看不出问题。
            try {
                SyncResult result = syncPlatformOrders(config);
                succeeded.add(config.getPlatform() + "(" + result.saved + "/" + result.pulled + ")");
            } catch (Exception e) {
                failed.add(config.getPlatform());
                log.error("平台订单同步失败: platform={}, shop={}", config.getPlatform(),
                        config.getShopName(), e);
            }
        }

        if (failed.isEmpty()) {
            log.info("订单同步完成: 成功={}", succeeded);
        } else {
            // 🔴 有平台失败时用 error 级别 —— 否则「部分平台挂了」在日志里
            //    和「全部正常」长得一模一样，监控根本发现不了。
            log.error("订单同步完成但存在失败平台: 成功={}, 失败={}", succeeded, failed);
        }
    }

    /**
     * 同步单个平台的订单
     *
     * @return 同步结果（拉到几条 / 真存进去几条）
     * @throws RuntimeException 平台调用失败 / 未实现时向上抛，由调度器统一记录
     */
    @Timed(value = "sync.platform.orders", description = "同步平台订单")
    private SyncResult syncPlatformOrders(PlatformConfig config) {
        String platform = config.getPlatform();
        String shopId = config.getShopId();

        PlatformOrderSync sync = platformSyncRegistry.get(platform);
        if (sync == null) {
            throw new PlatformApiException(platform, "UNSUPPORTED_PLATFORM",
                    "暂不支持平台: " + platform
                            + "（已支持: " + platformSyncRegistry.registeredPlatforms() + "）");
        }

        // 📌 **先落一条 RUNNING 日志** —— 同步过程中进程挂了也能看到「这次开始了但没结束」。
        //    只在结束时写的话，中途 OOM / 容器被杀的同步在库里完全不留痕。
        SyncLog syncLog = startSyncLog(platform, shopId);

        // 同步最近1小时的订单
        LocalDateTime endTime = LocalDateTime.now();
        LocalDateTime startTime = endTime.minusHours(1);

        log.info("同步平台订单: platform={}, shopId={}, time={}", platform, shopId, startTime);

        int pulled;
        int saved;
        String errorMessage = null;
        try {
            // 📌 这里**不捕获**异常：平台调用失败必须让调用方知道。
            //    空壳平台（eBay/Lazada/TikTok）现在抛 PlatformApiException，
            //    不会再伪装成「同步成功，count=0」。
            List<Order> orders = sync.syncOrders(startTime, endTime, shopId);
            pulled = orders.size();

            saved = 0;
            for (Order order : orders) {
                try {
                    // 查询订单商品明细
                    List<OrderItem> items = sync.syncOrderItems(order.getPlatformOrderNo(), shopId);

                    // 调用订单服务保存订单
                    if (saveOrderToOrderService(order, items)) {
                        saved++;
                    }
                } catch (Exception e) {
                    // 📌 单条失败不中断整批 —— 但**必须计入 failCount**，
                    //    否则「拉到 10 单只存进 3 单」会被记成「全部成功」。
                    log.error("保存订单失败: {}", order.getPlatformOrderNo(), e);
                    if (errorMessage == null) {
                        errorMessage = "保存订单失败: " + order.getPlatformOrderNo() + " - " + e.getMessage();
                    }
                }
            }
        } catch (RuntimeException e) {
            // 📌 拉取阶段就炸了 → 必须把 RUNNING 落成 FAILED，
            //    否则库里永远留一条「同步中」的僵尸记录。
            finishSyncLog(syncLog, 0, 0, SyncStatus.FAILED, e.getMessage());
            throw e;
        }

        // 📌 状态判定必须看 saved 与 pulled 的关系，不能一律 SUCCESS：
        //    saved == 0 && pulled > 0 → 一单都没存进去 → FAILED（不是 SUCCESS）
        //    0 < saved < pulled       → PARTIAL
        //    saved == pulled          → SUCCESS（含 pulled == 0 的「真的没有新订单」）
        SyncStatus status;
        if (pulled > 0 && saved == 0) {
            status = SyncStatus.FAILED;
            if (errorMessage == null) {
                errorMessage = String.format("拉到 %d 单但一单都没存进去", pulled);
            }
        } else if (saved < pulled) {
            status = SyncStatus.PARTIAL;
        } else {
            status = SyncStatus.SUCCESS;
        }

        finishSyncLog(syncLog, pulled, saved, status, errorMessage);

        log.info("平台订单同步完成: platform={}, 拉到={}, 存入={}, 状态={}",
                platform, pulled, saved, status.getDescription());
        return new SyncResult(pulled, saved);
    }

    /**
     * 手动触发单个平台订单同步
     *
     * @param platform 平台类型
     * @param shopId   店铺ID
     */
    public void syncPlatformOrders(String platform, String shopId) {
        log.info("手动触发订单同步: platform={}, shopId={}", platform, shopId);

        // 创建一个虚拟的 PlatformConfig 用于调用
        PlatformConfig config = new PlatformConfig();
        config.setPlatform(platform);
        config.setShopId(shopId);
        config.setShopName("手动触发");
        config.setStatus(1);

        syncPlatformOrders(config);
    }

    /**
     * 保存订单到订单服务
     *
     * @return {@code true} 表示这单真的落库了（新建或已存在都算「处理成功」）
     */
    @Timed(value = "sync.save.order", description = "保存订单到订单服务")
    // 📌 包级可见（不是 private）：这样才能写单测直接验证
    //    「后端返回 Result<Order> 时必须拆开取 data」这件事 ——
    //    之前拆错了，`existingOrder != null` 恒成立，一单都同步不进来。
    boolean saveOrderToOrderService(Order order, List<OrderItem> items) {
        // 检查订单是否已存在
        // ⚠️ 后端返回的是 Result<Order>，必须拆开取 data ——
        //    直接拿整个 Result 当 Order 用，会得到一个字段全空的对象，
        //    `!= null` 恒成立 → 每一次同步都「订单已存在，跳过」，一单都存不进来。
        Result<Order> existingResult = orderServiceClient
                .getOrderByPlatformOrderNo(order.getPlatform(), order.getPlatformOrderNo());
        Order existingOrder = existingResult == null ? null : existingResult.getData();
        if (existingOrder != null) {
            log.info("订单已存在，跳过: {}", order.getPlatformOrderNo());
            // 📌 **已存在也算处理成功** —— 它确实在库里，不是「丢了」。
            return true;
        }

        // 调用订单服务保存订单
        Result<Long> createdResult = orderServiceClient
                .createOrder(new OrderServiceClient.OrderCreateRequest(order, items));
        Long orderId = createdResult == null ? null : createdResult.getData();
        if (orderId == null) {
            // 📌 **返回值是 null 视为失败，不能当成功** ——
            //    以前这里无条件 log.info「保存成功」，接口返回 null 也是成功，
            //    于是一单都没存进去、同步日志却写着「全部成功」。
            throw new IllegalStateException("订单服务未返回订单 ID: platformOrderNo="
                    + order.getPlatformOrderNo());
        }
        log.info("订单保存成功: platformOrderNo={}, orderId={}", order.getPlatformOrderNo(), orderId);
        return true;
    }

    // ==================== 同步日志 ====================

    private SyncLog startSyncLog(String platform, String shopId) {
        SyncLog syncLog = new SyncLog();
        syncLog.setPlatform(platform);
        syncLog.setShopId(shopId);
        syncLog.setSyncType(SyncType.ORDER.name());
        syncLog.setStartTime(LocalDateTime.now());
        syncLog.setSuccessCount(0);
        syncLog.setSavedCount(0);
        syncLog.setFailCount(0);
        syncLog.setStatus(SyncStatus.RUNNING.name());
        syncLog.setCreateTime(LocalDateTime.now());
        syncLogMapper.insert(syncLog);
        return syncLog;
    }

    private void finishSyncLog(SyncLog syncLog, int pulled, int saved,
                               SyncStatus status, String errorMessage) {
        syncLog.setEndTime(LocalDateTime.now());
        syncLog.setSuccessCount(pulled);
        syncLog.setSavedCount(saved);
        syncLog.setFailCount(Math.max(pulled - saved, 0));
        syncLog.setStatus(status.name());
        syncLog.setErrorMessage(errorMessage);
        syncLogMapper.updateById(syncLog);
    }

    /**
     * 一次同步的结果。
     *
     * @param pulled 从平台拉到的订单数
     * @param saved  真存进订单服务的订单数（已存在的不重复存，但算处理成功）
     */
    public static class SyncResult {
        private final int pulled;
        private final int saved;

        public SyncResult(int pulled, int saved) {
            this.pulled = pulled;
            this.saved = saved;
        }

        public int getPulled() {
            return pulled;
        }

        public int getSaved() {
            return saved;
        }
    }
}
