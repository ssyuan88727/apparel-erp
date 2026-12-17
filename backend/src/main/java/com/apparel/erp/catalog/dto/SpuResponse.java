package com.apparel.erp.catalog.dto;

import java.time.Instant;
import java.util.List;

public record SpuResponse(
        Long id,
        String spuCode,
        String name,
        String category,
        String description,
        String imageUrl,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt,
        List<SkuResponse> skus
) {
}
