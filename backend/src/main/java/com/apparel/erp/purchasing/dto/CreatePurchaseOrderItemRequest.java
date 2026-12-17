package com.apparel.erp.purchasing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreatePurchaseOrderItemRequest(
        @NotNull(message = "SKU ID 不可為空")
        Long skuId,

        @Size(max = 100, message = "廠商貨號快照長度不可超過 100 字")
        String supplierSkuCode,

        @NotNull(message = "進貨數量不可為空")
        @Min(value = 1, message = "進貨數量必須大於 0")
        Integer quantity,

        @NotNull(message = "進貨單位成本不可為空")
        @DecimalMin(value = "0.0000", message = "進貨單位成本不可為負數")
        BigDecimal unitCost
) {
}
