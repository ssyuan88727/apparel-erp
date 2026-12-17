package com.apparel.erp.sales.domain;

import lombok.Data;

import java.time.Instant;

@Data
public class ExcelColumnMapping {
    private Long id;
    private String systemFieldKey;
    private String excelHeaderName;
    private Boolean isRequired;
    private Instant updatedAt;
}
