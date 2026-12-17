package com.apparel.erp.catalog.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateSupplierSkuMappingRequest(
        @NotNull(message = "廠商 ID 不可為空")
        Long supplierId,

        @NotNull(message = "SKU ID 不可為空")
        Long skuId,

        @NotBlank(message = "廠商貨號不可為空")
        @Size(max = 100, message = "廠商貨號長度不可超過 100 字元")
        String supplierSkuCode,

        @DecimalMin(value = "0.00", message = "參考進價不可為負數")
        BigDecimal referencePurchasePrice
) {
}
