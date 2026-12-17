package com.apparel.erp.inventory.domain;

import lombok.Data;

import java.time.Instant;

@Data
public class InventoryAdjustment {
    private Long id;
    private String adjustmentNo;
    private String reasonType;
    private String status;
    private Instant adjustedAt;
    private String note;
    private Long createdBy;
    private Instant createdAt;
}
