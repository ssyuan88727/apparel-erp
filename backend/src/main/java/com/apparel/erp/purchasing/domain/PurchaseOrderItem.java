package com.apparel.erp.purchasing.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PurchaseOrderItem {
    private Long id;
    private Long purchaseOrderId;
    private Long skuId;
    private String supplierSkuCode;
    private Integer quantity;
    private BigDecimal unitCost;
    private BigDecimal lineAmount;
}
