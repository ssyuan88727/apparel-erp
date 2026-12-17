package com.apparel.erp.sales.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class SalesOrderItem {
    private Long id;
    private Long salesOrderId;
    private Long skuId;
    private String shopeeItemModelCode;
    private String shopeeItemName;
    private Integer quantity;
    private Integer returnedQuantity;
    private BigDecimal unitPrice;
    private BigDecimal unitCostSnapshot;
}
