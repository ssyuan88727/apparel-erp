package com.apparel.erp.sales.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record SalesReturnResponse(
        Long id,
        String returnNo,
        Long salesOrderId,
        String platformOrderNo,
        String status,
        OffsetDateTime inspectedAt,
        Long inspectedBy,
        String inspectedByName,
        String note,
        Integer totalReturnQty,
        Integer totalGoodQty,
        Integer totalDefectiveQty,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        List<SalesReturnItemResponse> items
) {
}
