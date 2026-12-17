package com.apparel.erp.catalog.dto;

import java.time.Instant;

public record SupplierResponse(
        Long id,
        String supplierCode,
        String name,
        String contactName,
        String phone,
        String bankAccount,
        String note,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
}
