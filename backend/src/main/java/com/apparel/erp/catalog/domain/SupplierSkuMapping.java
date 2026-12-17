package com.apparel.erp.catalog.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class SupplierSkuMapping {
    private Long id;
    private Long supplierId;
    private Long skuId;
    private String supplierSkuCode;
    private BigDecimal referencePurchasePrice;
    private Boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;
}
