package com.apparel.erp.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateShopeeSkuMappingRequest(
        @NotBlank(message = "蝦皮商品編碼不可為空")
        @Size(max = 128, message = "蝦皮商品編碼長度不可超過 128 字元")
        String shopeeItemModelCode,

        @Size(max = 500, message = "蝦皮品名長度不可超過 500 字元")
        String shopeeItemName,

        @Size(max = 200, message = "蝦皮規格名長度不可超過 200 字元")
        String shopeeModelName,

        @NotNull(message = "內部 SKU ID 不可為空")
        Long skuId
) {
}
