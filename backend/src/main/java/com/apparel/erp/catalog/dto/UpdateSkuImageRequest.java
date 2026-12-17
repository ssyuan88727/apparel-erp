package com.apparel.erp.catalog.dto;

import jakarta.validation.constraints.Size;

public record UpdateSkuImageRequest(
        @Size(max = 500, message = "圖片路徑長度不可超過 500 字元")
        String imageUrl
) {
}
