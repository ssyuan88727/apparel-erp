package com.apparel.erp.purchasing.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class SupplierCreditLedgerView {
    private Long id;
    private Long supplierId;
    private String entryType;
    private String referenceType;
    private Long referenceId;
    private String referenceNo;
    private BigDecimal amount;
    private BigDecimal balanceAfter;
    private String note;
    private Long createdBy;
    private String createdByName;
    private Instant createdAt;
}
