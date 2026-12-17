package com.apparel.erp.sales.dto;

import java.math.BigDecimal;

public record SalesReturnItemResponse(
        Long id,
        Long salesOrderItemId,
        Long skuId,
        String internalSkuCode,
        String spuName,
        String color,
        String size,
        String shopeeItemModelCode,
        String shopeeItemName,
        Integer returnQty,
        Integer goodQty,
        Integer defectiveQty,
        String defectiveDisposition,
        BigDecimal originalUnitCost
) {
}
