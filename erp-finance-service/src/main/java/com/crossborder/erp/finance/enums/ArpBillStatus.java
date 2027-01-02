package com.crossborder.erp.finance.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 应收应付单据状态
 */
@Getter
@AllArgsConstructor
public enum ArpBillStatus {
    OPEN("未结清"),
    PARTIAL("部分结清"),
    SETTLED("已结清"),
    WRITTEN_OFF("已坏账核销");

    private final String description;

    public static ArpBillStatus getByCode(String code) {
        for (ArpBillStatus type : values()) {
            if (type.name().equals(code)) {
                return type;
            }
        }
        return null;
    }

    public static String getDescription(String code) {
        ArpBillStatus type = getByCode(code);
        return type == null ? "未知" : type.getDescription();
    }
}
