package com.apparel.erp.catalog.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class SkuLookupRow {
    private Long skuId;
    private Long spuId;
    private String spuCode;
    private String spuName;
    private String internalSkuCode;
    private String color;
    private String size;
    private BigDecimal defaultRetailPrice;
    private String imageUrl;
    private Boolean isActive;
    private Long supplierId;
    private String supplierCode;
    private String supplierName;
    private String supplierSkuCode;
    private BigDecimal referencePurchasePrice;
}
