package com.apparel.erp.sales.service;

import com.apparel.erp.sales.domain.SalesOrderStatus;
import com.apparel.erp.sales.dto.ShopeeImportSummaryResponse.ManualReviewOrder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ParsedShopeeImportBatch(
        List<ParsedOrder> orders,
        int ignoredUnpaidOrders,
        List<ManualReviewOrder> manualReviewOrders
) {
    public ParsedShopeeImportBatch(List<ParsedOrder> orders, int ignoredUnpaidOrders) {
        this(orders, ignoredUnpaidOrders, List.of());
    }

    public record ParsedOrder(
            String platformOrderNo,
            SalesOrderStatus status,
            Instant orderCreatedAt,
            Instant completedAt,
            BigDecimal productTotalAmount,
            BigDecimal buyerShippingFee,
            BigDecimal sellerVoucher,
            BigDecimal sellerCoinCashback,
            BigDecimal transactionFee,
            BigDecimal serviceFee,
            BigDecimal paymentProcessingFee,
            BigDecimal returnShippingFee,
            List<ParsedOrderItem> items
    ) {
    }

    public record ParsedOrderItem(
            Long skuId,
            String shopeeItemModelCode,
            String shopeeItemName,
            String shopeeModelName,
            int quantity,
            int returnedQuantity,
            BigDecimal unitPrice
    ) {
    }
}
