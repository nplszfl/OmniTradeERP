package com.crossborder.erp.platform.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 同步类型
 */
@Getter
@AllArgsConstructor
public enum SyncType {
    ORDER("订单同步"),
    PRODUCT("商品同步");

    private final String description;

    public static SyncType getByCode(String code) {
        for (SyncType type : values()) {
            if (type.name().equals(code)) {
                return type;
            }
        }
        return null;
    }

    public static String getDescription(String code) {
        SyncType type = getByCode(code);
        return type == null ? "未知" : type.getDescription();
    }
}
