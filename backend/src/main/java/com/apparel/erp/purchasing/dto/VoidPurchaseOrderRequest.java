package com.apparel.erp.purchasing.dto;

import jakarta.validation.constraints.Size;

public record VoidPurchaseOrderRequest(
        @Size(max = 500, message = "作廢原因長度不可超過 500 字")
        String voidReason
) {
}
