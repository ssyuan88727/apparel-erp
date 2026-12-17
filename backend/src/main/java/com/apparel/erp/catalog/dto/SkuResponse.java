package com.apparel.erp.catalog.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record SkuResponse(
        Long id,
        Long spuId,
        String internalSkuCode,
        String color,
        String size,
        BigDecimal defaultRetailPrice,
        String imageUrl,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
}
