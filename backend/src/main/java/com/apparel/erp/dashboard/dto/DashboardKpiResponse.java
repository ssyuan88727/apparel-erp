package com.apparel.erp.dashboard.dto;

import java.math.BigDecimal;

public record DashboardKpiResponse(
        long shortageSkuCount,
        long pendingInspectionReturnCount,
        long pendingTransferPaymentCount,
        BigDecimal pendingTransferPaymentAmount,
        long monthlyCompletedOrderCount,
        BigDecimal monthlyRevenue,
        BigDecimal monthlyGrossProfit
) {
}
