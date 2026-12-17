package com.apparel.erp.catalog.dto;

import jakarta.validation.constraints.Size;

public record PatchShopeeSkuMappingRequest(
        @Size(max = 500, message = "蝦皮品名長度不可超過 500 字元")
        String shopeeItemName,

        @Size(max = 200, message = "蝦皮規格名長度不可超過 200 字元")
        String shopeeModelName,

        Long skuId,
        Boolean isActive
) {
}
