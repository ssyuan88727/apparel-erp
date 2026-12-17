package com.apparel.erp.inventory.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class InventoryLedgerView {
    private Long id;
    private Long skuId;
    private String changeType;
    private String referenceType;
    private Long referenceId;
    private Integer onHandBefore;
    private Integer onHandDelta;
    private Integer onHandAfter;
    private Integer reservedBefore;
    private Integer reservedDelta;
    private Integer reservedAfter;
    private BigDecimal avgUnitCostBefore;
    private BigDecimal transactionUnitCost;
    private BigDecimal avgUnitCostAfter;
    private String note;
    private Long createdBy;
    private String createdByName;
    private Instant createdAt;
}
