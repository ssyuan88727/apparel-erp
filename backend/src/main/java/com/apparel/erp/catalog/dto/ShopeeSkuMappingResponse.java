package com.apparel.erp.catalog.dto;

import java.time.Instant;

public record ShopeeSkuMappingResponse(
        Long id,
        String shopeeItemModelCode,
        String shopeeItemName,
        String shopeeModelName,
        Long skuId,
        String internalSkuCode,
        String spuName,
        String color,
        String size,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
}
