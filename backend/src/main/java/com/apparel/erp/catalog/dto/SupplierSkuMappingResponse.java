package com.apparel.erp.catalog.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record SupplierSkuMappingResponse(
        Long id,
        Long supplierId,
        String supplierCode,
        String supplierName,
        Long skuId,
        String internalSkuCode,
        String spuName,
        String color,
        String size,
        String supplierSkuCode,
        BigDecimal referencePurchasePrice,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
}
