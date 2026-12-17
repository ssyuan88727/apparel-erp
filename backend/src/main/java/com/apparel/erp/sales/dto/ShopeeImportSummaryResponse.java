package com.apparel.erp.sales.dto;

import java.util.List;

public record ShopeeImportSummaryResponse(
        int totalProcessedOrders,
        int createdOrders,
        int updatedOrders,
        int skippedOrders,
        int ignoredUnpaidOrders,
        int salesReturnsCreated,
        List<ManualReviewOrder> manualReviewOrders
) {
    public ShopeeImportSummaryResponse(
            int totalProcessedOrders,
            int createdOrders,
            int updatedOrders,
            int skippedOrders,
            int ignoredUnpaidOrders,
            int salesReturnsCreated) {
        this(totalProcessedOrders, createdOrders, updatedOrders, skippedOrders,
                ignoredUnpaidOrders, salesReturnsCreated, List.of());
    }

    public record ManualReviewOrder(
            String platformOrderNo,
            String reason
    ) {
    }
}
