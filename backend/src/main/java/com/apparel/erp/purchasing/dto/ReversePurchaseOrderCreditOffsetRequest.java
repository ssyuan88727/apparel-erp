package com.apparel.erp.purchasing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ReversePurchaseOrderCreditOffsetRequest(
        @DecimalMin(value = "0.01", message = "沖正金額必須大於 0")
        BigDecimal amount,

        @Size(max = 500, message = "備註長度不可超過 500 字")
        String note
) {
}
