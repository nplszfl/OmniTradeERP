package com.crossborder.erp.warehouse.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 退货往来单位类型
 */
@Getter
@AllArgsConstructor
public enum ReturnPartnerType {
    CUSTOMER("CUSTOMER", "客户"),
    SUPPLIER("SUPPLIER", "供应商");

    private final String code;
    private final String description;

    public static ReturnPartnerType getByCode(String code) {
        for (ReturnPartnerType type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        return null;
    }

    public static String getDescription(String code) {
        ReturnPartnerType type = getByCode(code);
        return type == null ? code : type.getDescription();
    }
}
