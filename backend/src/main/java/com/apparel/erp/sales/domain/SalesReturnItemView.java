package com.apparel.erp.sales.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class SalesReturnItemView {
    private Long id;
    private Long salesReturnId;
    private Long salesOrderItemId;
    private Long skuId;
    private String internalSkuCode;
    private String spuName;
    private String color;
    private String size;
    private String shopeeItemModelCode;
    private String shopeeItemName;
    private Integer returnQty;
    private Integer goodQty;
    private Integer defectiveQty;
    private String defectiveDisposition;
    private BigDecimal originalUnitCost;
}
