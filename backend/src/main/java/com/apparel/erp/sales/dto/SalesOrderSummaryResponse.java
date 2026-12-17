package com.apparel.erp.sales.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record SalesOrderSummaryResponse(
        Long id,
        String platformOrderNo,
        String status,
        OffsetDateTime orderCreatedAt,
        OffsetDateTime completedAt,
        BigDecimal productTotalAmount,
        BigDecimal buyerShippingFee,
        BigDecimal sellerVoucher,
        BigDecimal sellerCoinCashback,
        BigDecimal transactionFee,
        BigDecimal serviceFee,
        BigDecimal paymentProcessingFee,
        BigDecimal returnShippingFee,
        BigDecimal totalCogs,
        BigDecimal grossProfit,
        Integer itemCount,
        Integer totalQuantity,
        Integer totalReturnedQuantity,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
