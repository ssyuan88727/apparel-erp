package com.apparel.erp.inventory.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record InventoryOverviewItem(
        Long skuId,
        Long spuId,
        String spuCode,
        String spuName,
        String internalSkuCode,
        String color,
        String size,
        String imageUrl,
        Boolean skuActive,
        Integer onHand,
        Integer reserved,
        Integer available,
        BigDecimal avgUnitCost,
        Instant updatedAt
) {
}
