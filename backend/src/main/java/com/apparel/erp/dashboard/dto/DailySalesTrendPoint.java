package com.apparel.erp.dashboard.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailySalesTrendPoint(
        LocalDate date,
        long orderCount,
        BigDecimal revenue,
        BigDecimal grossProfit
) {
}
