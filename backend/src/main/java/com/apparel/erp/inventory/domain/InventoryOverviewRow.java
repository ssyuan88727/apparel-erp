package com.apparel.erp.inventory.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class InventoryOverviewRow {
    private Long skuId;
    private Long spuId;
    private String spuCode;
    private String spuName;
    private String internalSkuCode;
    private String color;
    private String size;
    private String imageUrl;
    private Boolean skuActive;
    private Integer onHand;
    private Integer reserved;
    private Integer available;
    private BigDecimal avgUnitCost;
    private Instant updatedAt;
}
