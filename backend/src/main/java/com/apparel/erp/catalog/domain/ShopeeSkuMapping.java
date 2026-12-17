package com.apparel.erp.catalog.domain;

import lombok.Data;

import java.time.Instant;

@Data
public class ShopeeSkuMapping {
    private Long id;
    private String shopeeItemModelCode;
    private String shopeeItemName;
    private String shopeeModelName;
    private Long skuId;
    private Boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;
}
