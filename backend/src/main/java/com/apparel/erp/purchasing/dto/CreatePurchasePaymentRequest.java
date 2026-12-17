package com.apparel.erp.purchasing.dto;

import com.apparel.erp.purchasing.domain.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record CreatePurchasePaymentRequest(
        @NotNull(message = "付款方式不可為空")
        PaymentMethod paymentMethod,

        @NotNull(message = "付款金額不可為空")
        @DecimalMin(value = "0.01", message = "付款金額必須大於 0")
        BigDecimal amount,

        OffsetDateTime paidAt,

        @Size(max = 500, message = "備註長度不可超過 500 字")
        String note
) {
}
