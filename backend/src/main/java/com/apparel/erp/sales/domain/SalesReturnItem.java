package com.apparel.erp.sales.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class SalesReturnItem {
    private Long id;
    private Long salesReturnId;
    private Long salesOrderItemId;
    private Long skuId;
    private Integer returnQty;
    private Integer goodQty;
    private Integer defectiveQty;
    private String defectiveDisposition;
    private BigDecimal originalUnitCost;
}
