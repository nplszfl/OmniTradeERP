package com.crossborder.erp.finance.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 应收应付方向
 */
@Getter
@AllArgsConstructor
public enum ArpDirection {
    RECEIVABLE("应收"),
    PAYABLE("应付");

    private final String description;

    public static ArpDirection getByCode(String code) {
        for (ArpDirection type : values()) {
            if (type.name().equals(code)) {
                return type;
            }
        }
        return null;
    }

    public static String getDescription(String code) {
        ArpDirection type = getByCode(code);
        return type == null ? "未知" : type.getDescription();
    }
}
