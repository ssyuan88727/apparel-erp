package com.apparel.erp.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateSpuRequest(
        @NotBlank(message = "品名不可為空")
        @Size(max = 200, message = "品名長度不可超過 200 字元")
        String name,

        @Size(max = 100, message = "分類長度不可超過 100 字元")
        String category,

        @Size(max = 1000, message = "描述長度不可超過 1000 字元")
        String description,

        @Size(max = 500, message = "圖片路徑長度不可超過 500 字元")
        String imageUrl,

        @NotNull(message = "啟用狀態不可為空")
        Boolean isActive
) {
    public UpdateSpuRequest(String name, String category, String description, Boolean isActive) {
        this(name, category, description, null, isActive);
    }
}
