package com.crossborder.erp.platform.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 同步任务状态
 *
 * <p>📌 <b>PARTIAL 是独立状态，不能并进 SUCCESS</b>：
 * 「拉到了 10 单、只存进去 3 单」既不是成功也不是失败 ——
 * 归到 SUCCESS 就再也没人能查出「数据缺了 7 单」，
 * 归到 FAILED 会让监控告警响个不停（其实大部分是好的）。</p>
 */
@Getter
@AllArgsConstructor
public enum SyncStatus {
    RUNNING("同步中"),
    SUCCESS("全部成功"),
    PARTIAL("部分成功"),
    FAILED("失败");

    private final String description;

    public static SyncStatus getByCode(String code) {
        for (SyncStatus status : values()) {
            if (status.name().equals(code)) {
                return status;
            }
        }
        return null;
    }

    public static String getDescription(String code) {
        SyncStatus status = getByCode(code);
        return status == null ? "未知" : status.getDescription();
    }
}
