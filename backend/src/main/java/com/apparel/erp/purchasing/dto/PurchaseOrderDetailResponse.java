package com.apparel.erp.purchasing.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PurchaseOrderDetailResponse(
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
        BigDecimal voidVarianceAmount,
        Instant purchasedAt,
        String note,
        Instant voidedAt,
        String voidReason,
        Long createdBy,
        String createdByName,
        Instant createdAt,
        Instant updatedAt,
        List<PurchaseOrderItemResponse> items,
        List<PurchasePaymentResponse> payments,
        List<SupplierCreditLedgerItemResponse> creditOffsets
) {
}
