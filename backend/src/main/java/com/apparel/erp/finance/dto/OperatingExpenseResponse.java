package com.apparel.erp.finance.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record OperatingExpenseResponse(
        Long id,
        String expenseNo,
        String expenseType,
        Long purchaseOrderId,
        String poNo,
        BigDecimal amount,
        Instant incurredAt,
        String note,
        Long createdBy,
        String createdByName,
        Instant createdAt
) {
}
