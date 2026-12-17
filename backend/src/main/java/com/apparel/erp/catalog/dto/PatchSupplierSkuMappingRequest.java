package com.apparel.erp.catalog.dto;

import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;

public record PatchSupplierSkuMappingRequest(
        @DecimalMin(value = "0.00", message = "參考進價不可為負數")
        BigDecimal referencePurchasePrice,
        Boolean isActive
) {
}
