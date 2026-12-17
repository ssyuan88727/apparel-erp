package com.apparel.erp.sales.dto;

import java.math.BigDecimal;

public record SalesOrderItemResponse(
        Long id,
        Long skuId,
        String internalSkuCode,
        String spuName,
        String color,
        String size,
        String shopeeItemModelCode,
        String shopeeItemName,
        Integer quantity,
        Integer returnedQuantity,
        BigDecimal unitPrice,
        BigDecimal unitCostSnapshot
) {
}
