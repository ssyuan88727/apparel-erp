package com.apparel.erp.purchasing.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class PurchasePaymentView {
    private Long id;
    private String paymentNo;
    private Long purchaseOrderId;
    private String poNo;
    private Long supplierId;
    private String supplierName;
    private String paymentMethod;
    private BigDecimal amount;
    private String status;
    private Instant paidAt;
    private Instant reconciledAt;
    private Instant voidedAt;
    private String note;
    private Long createdBy;
    private String createdByName;
    private Instant createdAt;
    private Instant updatedAt;
}
