package com.apparel.erp.inventory.dto;

import java.math.BigDecimal;

public record InventoryAdjustmentItemResponse(
        Long id,
        Long skuId,
        String internalSkuCode,
        String spuName,
        String color,
        String size,
        Integer quantity,
        BigDecimal unitCostSnapshot,
        String note
) {
}
