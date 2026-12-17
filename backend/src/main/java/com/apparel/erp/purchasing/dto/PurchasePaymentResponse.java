package com.apparel.erp.purchasing.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record PurchasePaymentResponse(
        Long id,
        String paymentNo,
        Long purchaseOrderId,
        String poNo,
        Long supplierId,
        String supplierName,
        String paymentMethod,
        BigDecimal amount,
        String status,
        Instant paidAt,
        Instant reconciledAt,
        Instant voidedAt,
        String note,
        Long createdBy,
        String createdByName,
        Instant createdAt,
        Instant updatedAt
) {
}
