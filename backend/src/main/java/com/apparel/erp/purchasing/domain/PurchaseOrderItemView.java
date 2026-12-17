package com.apparel.erp.purchasing.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PurchaseOrderItemView {
    private Long id;
    private Long purchaseOrderId;
    private Long skuId;
    private String internalSkuCode;
    private String spuName;
    private String color;
    private String size;
    private String supplierSkuCode;
    private Integer quantity;
    private BigDecimal unitCost;
    private BigDecimal lineAmount;
}
