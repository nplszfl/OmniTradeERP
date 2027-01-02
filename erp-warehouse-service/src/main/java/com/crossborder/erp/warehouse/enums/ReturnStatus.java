package com.crossborder.erp.warehouse.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 退货单状态
 *
 * <p>状态机（刻意与出入库单的 0/1/-1 分开 —— 退货多了「审核」和「退款」两个环节）：</p>
 * <pre>
 * APPLIED ──approve──▶ APPROVED ──receive/ship──▶ RECEIVED / SHIPPED ──complete──▶ COMPLETED
 *    │                     │
 *    └──cancel──▶ CANCELLED   └──reject──▶ REJECTED
 * </pre>
 *
 * <p>📌 <b>为什么 RECEIVED / SHIPPED 不能直接等于 COMPLETED</b>：
 * 货收回来了 ≠ 钱退完了。退款是独立的一步（可能分批退、可能走财务的应收应付单），
 * 合成一个状态就再也查不出「哪些退货收了货但还没退钱」——
 * 而这正是财务最需要盯的清单。</p>
 */
@Getter
@AllArgsConstructor
public enum ReturnStatus {
    APPLIED("APPLIED", "已申请"),
    APPROVED("APPROVED", "已审核"),
    REJECTED("REJECTED", "已驳回"),
    RECEIVED("RECEIVED", "已收货"),
    SHIPPED("SHIPPED", "已发出"),
    COMPLETED("COMPLETED", "已完成"),
    CANCELLED("CANCELLED", "已取消");

    private final String code;
    private final String description;

    public static ReturnStatus getByCode(String code) {
        for (ReturnStatus type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        return null;
    }

    public static String getDescription(String code) {
        ReturnStatus type = getByCode(code);
        return type == null ? code : type.getDescription();
    }
}
