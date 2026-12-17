package com.apparel.erp.purchasing.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record SupplierCreditLedgerItemResponse(
        Long id,
        Long supplierId,
        String entryType,
        String referenceType,
        Long referenceId,
        String referenceNo,
        BigDecimal amount,
        BigDecimal balanceAfter,
        String note,
        Long createdBy,
        String createdByName,
        Instant createdAt
) {
}
