package com.apparel.erp.purchasing.dto;

import java.math.BigDecimal;

public record PurchaseOrderItemResponse(
        Long id,
        Long skuId,
        String internalSkuCode,
        String spuName,
        String color,
        String size,
        String supplierSkuCode,
        Integer quantity,
        BigDecimal unitCost,
        BigDecimal lineAmount
) {
}
