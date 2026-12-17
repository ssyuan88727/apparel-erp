package com.apparel.erp.catalog.domain;

import lombok.Data;

import java.time.Instant;

@Data
public class Supplier {
    private Long id;
    private String supplierCode;
    private String name;
    private String contactName;
    private String phone;
    private String bankAccount;
    private String note;
    private Boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;
}
