package com.crossborder.erp.warehouse.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 退货商品状况
 *
 * <p>📌 <b>为什么必须有这一列</b>：退回来的货不一定是好的。
 * 没这一列，损坏的货会和完好的货混进同一个库位，
 * 拣货员拿到才发现是坏的 —— 而那时订单已经发出去了。</p>
 */
@Getter
@AllArgsConstructor
public enum ItemCondition {
    GOOD("GOOD", "完好"),
    DAMAGED("DAMAGED", "损坏"),
    MISSING_PARTS("MISSING_PARTS", "缺件");

    private final String code;
    private final String description;

    public static ItemCondition getByCode(String code) {
        for (ItemCondition type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        return null;
    }

    public static String getDescription(String code) {
        ItemCondition type = getByCode(code);
        return type == null ? code : type.getDescription();
    }
}
