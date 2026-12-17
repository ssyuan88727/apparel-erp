package com.apparel.erp.purchasing.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record PurchaseOrderSummaryResponse(
        Long id,
        String poNo,
        Long supplierId,
        String supplierCode,
        String supplierName,
        String status,
        BigDecimal totalAmount,
        BigDecimal reconciledPaidAmount,
        BigDecimal pendingPaidAmount,
        BigDecimal activePaidAmount,
        BigDecimal netCreditOffsetAmount,
        BigDecimal remainingPayableAmount,
        String paymentStatus,
        Instant purchasedAt,
        String note,
        Instant voidedAt,
        String voidReason,
        Long createdBy,
        String createdByName,
        Instant createdAt,
        Instant updatedAt
) {
}
