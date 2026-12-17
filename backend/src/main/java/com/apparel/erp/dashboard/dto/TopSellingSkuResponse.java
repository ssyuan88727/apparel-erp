package com.apparel.erp.dashboard.dto;

public record TopSellingSkuResponse(
        Long skuId,
        String internalSkuCode,
        String spuName,
        String color,
        String size,
        int grossQuantity,
        int returnedQuantity,
        int netQuantity
) {
}
