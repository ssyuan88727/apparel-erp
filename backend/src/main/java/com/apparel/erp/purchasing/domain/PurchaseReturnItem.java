package com.apparel.erp.purchasing.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PurchaseReturnItem {
    private Long id;
    private Long purchaseReturnId;
    private Long skuId;
    private Integer quantity;
    private BigDecimal unitCostSnapshot;
    private BigDecimal refundAmount;
}
