package com.apparel.erp.purchasing.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class PurchaseOrderSummaryRow {
    private Long id;
    private String poNo;
    private Long supplierId;
    private String supplierCode;
    private String supplierName;
    private String status;
    private BigDecimal totalAmount;
    private BigDecimal reconciledPaidAmount;
    private BigDecimal pendingPaidAmount;
    private BigDecimal netCreditOffsetAmount;
    private Instant purchasedAt;
    private String note;
    private Instant voidedAt;
    private String voidReason;
    private Long createdBy;
    private String createdByName;
    private Instant createdAt;
    private Instant updatedAt;
}
