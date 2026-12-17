package com.apparel.erp.purchasing.dto;

import java.time.OffsetDateTime;

public record ReconcilePurchasePaymentRequest(
        OffsetDateTime reconciledAt
) {
}
