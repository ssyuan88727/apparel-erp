package com.apparel.erp.sales.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record InspectSalesReturnRequest(
        @NotEmpty(message = "驗收明細不可為空")
        @Valid
        List<InspectSalesReturnItemRequest> items,

        @Size(max = 500, message = "備註不可超過 500 字元")
        String note
) {
}
