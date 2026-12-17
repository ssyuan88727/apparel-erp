package com.apparel.erp.inventory.dto;

import java.time.Instant;
import java.util.List;

public record InventoryAdjustmentResponse(
        Long id,
        String adjustmentNo,
        String reasonType,
        String status,
        Instant adjustedAt,
        String note,
        Long createdBy,
        Instant createdAt,
        List<InventoryAdjustmentItemResponse> items
) {
}
