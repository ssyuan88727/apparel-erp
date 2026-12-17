package com.apparel.erp.purchasing.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class PurchaseReturn {
    private Long id;
    private String returnNo;
    private Long supplierId;
    private String status;
    private BigDecimal creditRefundAmount;
    private BigDecimal deductedInventoryCost;
    private Instant returnedAt;
    private String note;
    private Long createdBy;
    private Instant createdAt;
}
