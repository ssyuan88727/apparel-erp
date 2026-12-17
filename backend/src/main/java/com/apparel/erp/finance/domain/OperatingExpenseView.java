package com.apparel.erp.finance.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class OperatingExpenseView {
    private Long id;
    private String expenseNo;
    private String expenseType;
    private Long purchaseOrderId;
    private String poNo;
    private BigDecimal amount;
    private Instant incurredAt;
    private String note;
    private Long createdBy;
    private String createdByName;
    private Instant createdAt;
}
