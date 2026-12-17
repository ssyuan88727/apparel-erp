package com.apparel.erp.sales.domain;

import lombok.Data;

import java.time.Instant;

@Data
public class SalesReturn {
    private Long id;
    private String returnNo;
    private Long salesOrderId;
    private String status;
    private Instant inspectedAt;
    private Long inspectedBy;
    private String note;
    private Instant createdAt;
    private Instant updatedAt;
}
