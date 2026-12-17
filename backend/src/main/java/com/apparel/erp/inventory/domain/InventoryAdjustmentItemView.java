package com.apparel.erp.inventory.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class InventoryAdjustmentItemView {
    private Long id;
    private Long adjustmentId;
    private Long skuId;
    private String internalSkuCode;
    private String spuName;
    private String color;
    private String size;
    private Integer quantity;
    private BigDecimal unitCostSnapshot;
    private String note;
}
