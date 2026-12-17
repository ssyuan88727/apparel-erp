package com.apparel.erp.dashboard.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PendingTransferPaymentStats {
    private Long paymentCount;
    private BigDecimal totalAmount;
}
