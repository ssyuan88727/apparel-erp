package com.apparel.erp.purchasing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreatePurchaseReturnItemRequest(
        @NotNull(message = "SKU ID 不可為空")
        Long skuId,

        @NotNull(message = "退貨數量不可為空")
        @Min(value = 1, message = "退貨數量必須大於 0")
        Integer quantity,

        @NotNull(message = "退還儲值金金額不可為空")
        @DecimalMin(value = "0.00", message = "退還儲值金金額不可為負數")
        BigDecimal refundAmount
) {
}
