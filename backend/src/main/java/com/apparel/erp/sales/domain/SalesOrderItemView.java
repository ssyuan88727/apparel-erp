package com.apparel.erp.sales.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class SalesOrderItemView {
    private Long id;
    private Long salesOrderId;
    private Long skuId;
    private String internalSkuCode;
    private String spuName;
    private String color;
    private String size;
    private String shopeeItemModelCode;
    private String shopeeItemName;
    private Integer quantity;
    private Integer returnedQuantity;
    private BigDecimal unitPrice;
    private BigDecimal unitCostSnapshot;
}
