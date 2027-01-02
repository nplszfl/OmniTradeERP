package com.crossborder.erp.platform.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 平台同步日志
 *
 * <p><b>为什么需要它</b>：平台模块有一个每 10 分钟跑一次的定时同步
 * （{@code OrderSyncSchedule.syncOrders} 上的 {@code @Scheduled}），
 * 而 <b>同步失败只留一行 log.error</b> ——
 * 日志会滚走，事后无从查起「昨天 14:20 那次同步到底成功了几单、失败了几单、为什么失败」。</p>
 *
 * <p>这张表在 {@code database/init.sql} 里<b>早就存在</b>（{@code t_sync_log}），
 * 但整个模块<b>没有实体、没有 Mapper、没有写路径</b> → 表永远是空的。</p>
 *
 * <p>📌 <b>关键字段 {@code savedCount} 与 {@code successCount} 的区别</b>：
 * {@code successCount} 是<b>从平台拉到的</b>订单数，
 * {@code savedCount} 是<b>真的存进订单服务</b>的订单数。
 * 拉到了 10 单但只存进去 3 单（7 单保存失败被 catch 掉了），
 * 两者不等 → 这正是「同步看起来成功、实际数据缺失」的现场。
 * 只记一个数就永远发现不了。</p>
 *
 * @author 火球鼠
 * @since 2027-01-02
 */
@Data
@TableName("t_sync_log")
public class SyncLog {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 平台类型 */
    private String platform;

    /** 店铺 ID */
    private String shopId;

    /** 同步类型：ORDER / PRODUCT */
    private String syncType;

    /** 开始时间 */
    private LocalDateTime startTime;

    /** 结束时间（RUNNING 状态下为空） */
    private LocalDateTime endTime;

    /** 从平台拉到的条数 */
    private Integer successCount;

    /** 成功保存进订单服务的条数 */
    private Integer savedCount;

    /** 失败条数（拉取失败或保存失败） */
    private Integer failCount;

    /** 状态：RUNNING / SUCCESS / FAILED / PARTIAL */
    private String status;

    /** 错误信息（FAILED / PARTIAL 时有值） */
    private String errorMessage;

    private LocalDateTime createTime;
}
