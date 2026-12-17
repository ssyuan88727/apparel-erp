package com.apparel.erp.dashboard.domain;

import lombok.Data;

@Data
public class TopSellingSkuRow {
    private Long skuId;
    private String internalSkuCode;
    private String spuName;
    private String color;
    private String size;
    private Integer grossQuantity;
    private Integer returnedQuantity;
    private Integer netQuantity;
}
