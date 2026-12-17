package com.apparel.erp.purchasing.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PurchaseReturnItemView {
    private Long id;
    private Long purchaseReturnId;
    private Long skuId;
    private String internalSkuCode;
    private String spuName;
    private String color;
    private String size;
    private Integer quantity;
    private BigDecimal unitCostSnapshot;
    private BigDecimal refundAmount;
}
