package com.apparel.erp.catalog.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SpuBatchMatrixRequest(
        @NotBlank(message = "SPU 款號不可為空")
        @Size(max = 64, message = "SPU 款號長度不可超過 64 字元")
        String spuCode,

        @NotBlank(message = "品名不可為空")
        @Size(max = 200, message = "品名長度不可超過 200 字元")
        String name,

        @Size(max = 100, message = "分類長度不可超過 100 字元")
        String category,

        @Size(max = 1000, message = "描述長度不可超過 1000 字元")
        String description,

        @Size(max = 500, message = "圖片路徑長度不可超過 500 字元")
        String imageUrl,

        @NotEmpty(message = "至少須建立一筆 SKU")
        @Valid
        List<CreateSkuItemRequest> skus
) {
    public SpuBatchMatrixRequest(
            String spuCode,
            String name,
            String category,
            String description,
            List<CreateSkuItemRequest> skus) {
        this(spuCode, name, category, description, null, skus);
    }
}
