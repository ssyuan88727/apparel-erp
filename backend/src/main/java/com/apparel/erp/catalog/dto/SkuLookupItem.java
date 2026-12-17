package com.apparel.erp.catalog.dto;

import java.math.BigDecimal;

public record SkuLookupItem(
        Long skuId,
        Long spuId,
        String spuCode,
        String spuName,
        String internalSkuCode,
        String color,
        String size,
        BigDecimal defaultRetailPrice,
        String imageUrl,
        Boolean isActive,
        Long supplierId,
        String supplierCode,
        String supplierName,
        String supplierSkuCode,
        BigDecimal referencePurchasePrice
) {
}
