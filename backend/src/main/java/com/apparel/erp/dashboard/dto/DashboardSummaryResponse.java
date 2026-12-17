package com.apparel.erp.dashboard.dto;

import java.util.List;

public record DashboardSummaryResponse(
        DashboardKpiResponse kpis,
        List<DailySalesTrendPoint> dailySalesTrend,
        List<TopSellingSkuResponse> topSellingSkus
) {
}
