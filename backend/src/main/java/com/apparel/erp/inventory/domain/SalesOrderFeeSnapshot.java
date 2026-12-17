package com.apparel.erp.inventory.domain;

import java.math.BigDecimal;

/**
 * Immutable fee snapshot for a sales order header.
 * Note: buyerShippingFee is collected on behalf of the platform/carrier and is
 * explicitly excluded from gross profit calculation.
 */
public record SalesOrderFeeSnapshot(
        BigDecimal productTotalAmount,
        BigDecimal buyerShippingFee,
        BigDecimal sellerVoucher,
        BigDecimal sellerCoinCashback,
        BigDecimal transactionFee,
        BigDecimal serviceFee,
        BigDecimal paymentProcessingFee,
        BigDecimal returnShippingFee
) {
}
