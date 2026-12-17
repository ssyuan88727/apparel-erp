package com.apparel.erp.inventory.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class SkuInventory {
    private Long skuId;
    private Integer onHand;
    private Integer reserved;
    private BigDecimal avgUnitCost;
    private Instant updatedAt;
}
