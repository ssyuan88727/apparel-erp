package com.apparel.erp.inventory.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class InventoryAdjustmentItem {
    private Long id;
    private Long adjustmentId;
    private Long skuId;
    private Integer quantity;
    private BigDecimal unitCostSnapshot;
    private String note;
}
