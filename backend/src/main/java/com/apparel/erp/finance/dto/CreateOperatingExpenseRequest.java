package com.apparel.erp.finance.dto;

import com.apparel.erp.finance.domain.OperatingExpenseType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record CreateOperatingExpenseRequest(
        @NotNull(message = "費用類型不可為空")
        OperatingExpenseType expenseType,

        Long purchaseOrderId,

        @NotNull(message = "費用金額不可為空")
        @DecimalMin(value = "0.01", message = "費用金額必須大於 0")
        BigDecimal amount,

        OffsetDateTime incurredAt,

        @Size(max = 500, message = "備註長度不可超過 500 字")
        String note
) {
}
