package com.crossborder.erp.finance.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 应收应付往来单位类型
 */
@Getter
@AllArgsConstructor
public enum ArpPartnerType {
    CUSTOMER("客户"),
    SUPPLIER("供应商");

    private final String description;

    public static ArpPartnerType getByCode(String code) {
        for (ArpPartnerType type : values()) {
            if (type.name().equals(code)) {
                return type;
            }
        }
        return null;
    }

    public static String getDescription(String code) {
        ArpPartnerType type = getByCode(code);
        return type == null ? "未知" : type.getDescription();
    }
}
