package com.apparel.erp.purchasing.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class PurchaseOrder {
    private Long id;
    private String poNo;
    private Long supplierId;
    private String status;
    private BigDecimal totalAmount;
    private Instant purchasedAt;
    private String note;
    private Instant voidedAt;
    private String voidReason;
    private Long createdBy;
    private Instant createdAt;
    private Instant updatedAt;
}
