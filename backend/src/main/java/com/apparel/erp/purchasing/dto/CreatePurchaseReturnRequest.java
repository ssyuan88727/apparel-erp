package com.apparel.erp.purchasing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

public record CreatePurchaseReturnRequest(
        @NotNull(message = "廠商 ID 不可為空")
        Long supplierId,

        OffsetDateTime returnedAt,

        @Size(max = 500, message = "備註長度不可超過 500 字")
        String note,

        @NotEmpty(message = "退貨明細不可為空")
        @Valid
        List<CreatePurchaseReturnItemRequest> items
) {
}
