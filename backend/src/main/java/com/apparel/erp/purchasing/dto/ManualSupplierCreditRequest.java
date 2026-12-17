package com.apparel.erp.purchasing.dto;

import com.apparel.erp.purchasing.domain.ManualCreditEntryType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ManualSupplierCreditRequest(
        @NotNull(message = "分錄類型不可為空")
        ManualCreditEntryType entryType,

        @NotNull(message = "金額不可為空")
        @DecimalMin(value = "0.01", message = "金額必須大於 0")
        BigDecimal amount,

        @Size(max = 500, message = "備註長度不可超過 500 字")
        String note
) {
}
