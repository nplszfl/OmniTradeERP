package com.crossborder.erp.warehouse.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 退货类型
 *
 * <p>SALES 销售退货 = 客户把货退回来（货进仓库，"钱退给客户"）；
 * PURCHASE 采购退货 = 我们把货退给供应商（货出仓库，"向供应商要钱"）。</p>
 *
 * <p>📌 <b>这两个方向在库存和资金上是完全相反的</b>，所以必须显式区分：
 * 销售退货生成<b>入库单</b>、采购退货生成<b>出库单</b>。弄反了库存会越退越少。</p>
 */
@Getter
@AllArgsConstructor
public enum ReturnType {
    SALES("SALES", "销售退货"),
    PURCHASE("PURCHASE", "采购退货");

    private final String code;
    private final String description;

    public static ReturnType getByCode(String code) {
        for (ReturnType type : values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        return null;
    }

    public static String getDescription(String code) {
        ReturnType type = getByCode(code);
        return type == null ? code : type.getDescription();
    }
}
