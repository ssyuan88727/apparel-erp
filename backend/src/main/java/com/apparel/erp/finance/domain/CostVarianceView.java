package com.apparel.erp.finance.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class CostVarianceView {
    private Long id;
    private String varianceType;
    private String referenceType;
    private Long referenceId;
    private String referenceNo;
    private BigDecimal varianceAmount;
    private Instant occurredAt;
    private String note;
    private Long createdBy;
    private String createdByName;
    private Instant createdAt;
}
