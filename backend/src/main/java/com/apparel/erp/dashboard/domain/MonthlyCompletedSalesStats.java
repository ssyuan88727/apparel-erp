package com.apparel.erp.dashboard.domain;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class MonthlyCompletedSalesStats {
    private Long orderCount;
    private BigDecimal totalRevenue;
    private BigDecimal totalGrossProfit;
}
