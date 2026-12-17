package com.apparel.erp.catalog.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class SupplierSkuMappingView {
    private Long id;
    private Long supplierId;
    private String supplierCode;
    private String supplierName;
    private Long skuId;
    private String internalSkuCode;
    private String spuName;
    private String color;
    private String size;
    private String supplierSkuCode;
    private BigDecimal referencePurchasePrice;
    private Boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;
}
