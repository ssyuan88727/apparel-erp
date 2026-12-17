package com.apparel.erp.sales.domain;

import lombok.Data;

import java.time.Instant;

@Data
public class SalesReturnSummaryRow {
    private Long id;
    private String returnNo;
    private Long salesOrderId;
    private String platformOrderNo;
    private String status;
    private Instant inspectedAt;
    private Long inspectedBy;
    private String inspectedByName;
    private String note;
    private Integer totalReturnQty;
    private Integer totalGoodQty;
    private Integer totalDefectiveQty;
    private Instant createdAt;
    private Instant updatedAt;
}
