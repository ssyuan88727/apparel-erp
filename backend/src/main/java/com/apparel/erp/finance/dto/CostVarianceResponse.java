package com.apparel.erp.finance.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record CostVarianceResponse(
        Long id,
        String varianceType,
        String referenceType,
        Long referenceId,
        String referenceNo,
        BigDecimal varianceAmount,
        Instant occurredAt,
        String note,
        Long createdBy,
        String createdByName,
        Instant createdAt
) {
}
