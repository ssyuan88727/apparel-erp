package com.apparel.erp.catalog.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateSkuItemRequest(
        @NotBlank(message = "內部 SKU 編碼不可為空")
        @Size(max = 64, message = "內部 SKU 編碼長度不可超過 64 字元")
        String internalSkuCode,

        @NotBlank(message = "顏色不可為空")
        @Size(max = 50, message = "顏色長度不可超過 50 字元")
        String color,

        @NotBlank(message = "尺碼不可為空")
        @Size(max = 50, message = "尺碼長度不可超過 50 字元")
        String size,

        @DecimalMin(value = "0.00", message = "預設售價不可為負數")
        BigDecimal defaultRetailPrice,

        @Size(max = 500, message = "圖片路徑長度不可超過 500 字元")
        String imageUrl
) {
    public CreateSkuItemRequest(
            String internalSkuCode,
            String color,
            String size,
            BigDecimal defaultRetailPrice) {
        this(internalSkuCode, color, size, defaultRetailPrice, null);
    }
}
