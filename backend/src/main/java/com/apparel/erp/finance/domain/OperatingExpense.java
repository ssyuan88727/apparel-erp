package com.apparel.erp.finance.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class OperatingExpense {
    private Long id;
    private String expenseNo;
    private String expenseType;
    private Long purchaseOrderId;
    private BigDecimal amount;
    private Instant incurredAt;
    private String note;
    private Long createdBy;
    private Instant createdAt;
}
