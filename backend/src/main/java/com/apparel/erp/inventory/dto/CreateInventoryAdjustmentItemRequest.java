package com.apparel.erp.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateInventoryAdjustmentItemRequest(
        @NotNull(message = "SKU ID 不可為空")
        Long skuId,

        @NotNull(message = "調整數量不可為空")
        @Min(value = 1, message = "調整數量必須大於 0")
        Integer quantity,

        @DecimalMin(value = "0.0000", message = "單位成本不可為負數")
        BigDecimal unitCost,

        @Size(max = 300, message = "明細備註長度不可超過 300 字元")
        String note
) {
}
