package com.apparel.erp.purchasing.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PurchaseReturnResponse(
        Long id,
        String returnNo,
        Long supplierId,
        String supplierCode,
        String supplierName,
        String status,
        BigDecimal creditRefundAmount,
        BigDecimal deductedInventoryCost,
        BigDecimal varianceAmount,
        Instant returnedAt,
        String note,
        Long createdBy,
        String createdByName,
        Instant createdAt,
        List<PurchaseReturnItemResponse> items
) {
}
