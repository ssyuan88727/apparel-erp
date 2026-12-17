package com.apparel.erp.finance.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class CostVariance {
    private Long id;
    private String varianceType;
    private String referenceType;
    private Long referenceId;
    private BigDecimal varianceAmount;
    private Instant occurredAt;
    private String note;
    private Long createdBy;
    private Instant createdAt;
}
