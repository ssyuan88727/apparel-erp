package com.apparel.erp.purchasing.dto;

import java.math.BigDecimal;

public record PurchaseReturnItemResponse(
        Long id,
        Long skuId,
        String internalSkuCode,
        String spuName,
        String color,
        String size,
        Integer quantity,
        BigDecimal unitCostSnapshot,
        BigDecimal refundAmount
) {
}
