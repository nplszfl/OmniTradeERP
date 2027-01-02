package com.crossborder.erp.finance.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 应收应付核销类型
 */
@Getter
@AllArgsConstructor
public enum ArpSettlementType {
    PAYMENT("收付款核销"),
    WRITEOFF("坏账核销");

    private final String description;

    public static ArpSettlementType getByCode(String code) {
        for (ArpSettlementType type : values()) {
            if (type.name().equals(code)) {
                return type;
            }
        }
        return null;
    }

    public static String getDescription(String code) {
        ArpSettlementType type = getByCode(code);
        return type == null ? "未知" : type.getDescription();
    }
}
