package com.apparel.erp.catalog.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class Sku {
    private Long id;
    private Long spuId;
    private String internalSkuCode;
    private String color;
    private String size;
    private BigDecimal defaultRetailPrice;
    private String imageUrl;
    private Boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;
}
