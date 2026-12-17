package com.apparel.erp.dashboard.domain;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class CompletedOrderMetricRow {
    private Instant completedAt;
    private BigDecimal productTotalAmount;
    private BigDecimal grossProfit;
}
