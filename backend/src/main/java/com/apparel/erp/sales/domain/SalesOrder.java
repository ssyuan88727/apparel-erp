package com.apparel.erp.sales.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class SalesOrder {
    private Long id;
    private String platformOrderNo;
    private String status;
    private Instant orderCreatedAt;
    private Instant completedAt;
    private BigDecimal productTotalAmount;
    private BigDecimal buyerShippingFee;
    private BigDecimal sellerVoucher;
    private BigDecimal sellerCoinCashback;
    private BigDecimal transactionFee;
    private BigDecimal serviceFee;
    private BigDecimal paymentProcessingFee;
    private BigDecimal returnShippingFee;
    private BigDecimal totalCogs;
    private BigDecimal grossProfit;
    private Instant createdAt;
    private Instant updatedAt;
}
