package com.apparel.erp.purchasing.dto;

import com.apparel.erp.common.response.PageResponse;

import java.math.BigDecimal;

public record SupplierCreditLedgerPageResponse(
        Long supplierId,
        String supplierCode,
        String supplierName,
        BigDecimal currentBalance,
        PageResponse<SupplierCreditLedgerItemResponse> ledger
) {
}
