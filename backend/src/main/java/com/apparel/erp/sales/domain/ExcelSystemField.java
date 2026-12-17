package com.apparel.erp.sales.domain;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public enum ExcelSystemField {
    ORDER_NO(true),
    ORDER_STATUS(true),
    ORDER_CREATED_AT(false),
    COMPLETED_AT(true),
    ITEM_ID(true),
    MODEL_ID(true),
    ITEM_NAME(true),
    MODEL_NAME(true),
    QTY_ORDERED(true),
    QTY_RETURNED(true),
    UNIT_PRICE(true),
    PRODUCT_TOTAL(true),
    BUYER_SHIPPING_FEE(true),
    SELLER_VOUCHER(true),
    SELLER_COIN_CASHBACK(true),
    TRANSACTION_FEE(true),
    SERVICE_FEE(true),
    PAYMENT_PROCESSING_FEE(true),
    RETURN_SHIPPING_FEE(true);

    private final boolean required;

    ExcelSystemField(boolean required) {
        this.required = required;
    }

    public boolean isRequired() {
        return required;
    }

    public static Optional<ExcelSystemField> fromKey(String key) {
        if (key == null) {
            return Optional.empty();
        }
        return Arrays.stream(values())
                .filter(f -> f.name().equals(key))
                .findFirst();
    }

    public static List<ExcelSystemField> requiredFields() {
        return Arrays.stream(values())
                .filter(ExcelSystemField::isRequired)
                .toList();
    }
}
