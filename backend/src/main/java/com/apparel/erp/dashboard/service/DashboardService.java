package com.apparel.erp.dashboard.service;

import com.apparel.erp.common.sequence.DocumentNumberGenerator;
import com.apparel.erp.dashboard.domain.CompletedOrderMetricRow;
import com.apparel.erp.dashboard.domain.MonthlyCompletedSalesStats;
import com.apparel.erp.dashboard.domain.PendingTransferPaymentStats;
import com.apparel.erp.dashboard.domain.TopSellingSkuRow;
import com.apparel.erp.dashboard.dto.DailySalesTrendPoint;
import com.apparel.erp.dashboard.dto.DashboardKpiResponse;
import com.apparel.erp.dashboard.dto.DashboardSummaryResponse;
import com.apparel.erp.dashboard.dto.TopSellingSkuResponse;
import com.apparel.erp.dashboard.mapper.DashboardMapper;
import com.apparel.erp.inventory.domain.InventoryCostCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final int TREND_DAYS = 30;
    private static final int TOP_SKU_LIMIT = 10;
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(
            InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

    private final DashboardMapper dashboardMapper;

    public DashboardSummaryResponse getSummary() {
        return getSummary(Instant.now());
    }

    public DashboardSummaryResponse getSummary(Instant referenceNow) {
        LocalDate todayTaipei = referenceNow.atZone(DocumentNumberGenerator.TAIPEI_ZONE).toLocalDate();

        // Month-to-date window in Asia/Taipei -> UTC half-open interval [monthStartUtc, monthEndUtc)
        LocalDate firstOfMonth = todayTaipei.withDayOfMonth(1);
        Instant monthStartUtc = firstOfMonth.atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant();
        Instant monthEndUtc = firstOfMonth.plusMonths(1).atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant();

        // Last 30 calendar days in Asia/Taipei (inclusive of today) -> UTC half-open interval [last30StartUtc, last30EndUtc)
        LocalDate trendStartDate = todayTaipei.minusDays(TREND_DAYS - 1L);
        Instant last30StartUtc = trendStartDate.atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant();
        Instant last30EndUtc = todayTaipei.plusDays(1).atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant();

        long shortageSkuCount = dashboardMapper.countShortageSkus();
        long pendingInspectionReturnCount = dashboardMapper.countPendingInspectionReturns();

        PendingTransferPaymentStats transferStats = dashboardMapper.selectPendingTransferPaymentStats();
        long pendingTransferCount = transferStats != null && transferStats.getPaymentCount() != null
                ? transferStats.getPaymentCount() : 0L;
        BigDecimal pendingTransferAmount = scaleMoney(
                transferStats != null ? transferStats.getTotalAmount() : null);

        MonthlyCompletedSalesStats monthlyStats = dashboardMapper.selectCompletedSalesStats(monthStartUtc, monthEndUtc);
        long monthlyOrderCount = monthlyStats != null && monthlyStats.getOrderCount() != null
                ? monthlyStats.getOrderCount() : 0L;
        BigDecimal monthlyRevenue = scaleMoney(monthlyStats != null ? monthlyStats.getTotalRevenue() : null);
        BigDecimal monthlyGrossProfit = scaleMoney(monthlyStats != null ? monthlyStats.getTotalGrossProfit() : null);

        DashboardKpiResponse kpis = new DashboardKpiResponse(
                shortageSkuCount,
                pendingInspectionReturnCount,
                pendingTransferCount,
                pendingTransferAmount,
                monthlyOrderCount,
                monthlyRevenue,
                monthlyGrossProfit
        );

        // Daily sales trend over last 30 Taiwan days (aggregated in Java by Asia/Taipei LocalDate)
        List<CompletedOrderMetricRow> recentOrders = dashboardMapper.selectCompletedOrderMetrics(
                last30StartUtc, last30EndUtc);
        Map<LocalDate, DailyAccumulator> dailyMap = new HashMap<>();
        for (CompletedOrderMetricRow row : recentOrders) {
            if (row.getCompletedAt() == null) {
                continue;
            }
            LocalDate taipeiDate = row.getCompletedAt().atZone(DocumentNumberGenerator.TAIPEI_ZONE).toLocalDate();
            DailyAccumulator acc = dailyMap.computeIfAbsent(taipeiDate, d -> new DailyAccumulator());
            acc.orderCount++;
            if (row.getProductTotalAmount() != null) {
                acc.revenue = acc.revenue.add(row.getProductTotalAmount());
            }
            if (row.getGrossProfit() != null) {
                acc.grossProfit = acc.grossProfit.add(row.getGrossProfit());
            }
        }

        List<DailySalesTrendPoint> dailyTrend = new ArrayList<>(TREND_DAYS);
        for (int i = 0; i < TREND_DAYS; i++) {
            LocalDate date = trendStartDate.plusDays(i);
            DailyAccumulator acc = dailyMap.get(date);
            if (acc == null) {
                dailyTrend.add(new DailySalesTrendPoint(date, 0L, ZERO_MONEY, ZERO_MONEY));
            } else {
                dailyTrend.add(new DailySalesTrendPoint(
                        date,
                        acc.orderCount,
                        scaleMoney(acc.revenue),
                        scaleMoney(acc.grossProfit)));
            }
        }

        // Top 10 SKUs strictly ranked by net quantity SUM(quantity - returned_quantity)
        List<TopSellingSkuResponse> topSkus = dashboardMapper
                .selectTopSellingSkusByNetQty(last30StartUtc, last30EndUtc, TOP_SKU_LIMIT)
                .stream()
                .map(this::toTopSkuResponse)
                .toList();

        return new DashboardSummaryResponse(kpis, dailyTrend, topSkus);
    }

    private TopSellingSkuResponse toTopSkuResponse(TopSellingSkuRow row) {
        return new TopSellingSkuResponse(
                row.getSkuId(),
                row.getInternalSkuCode(),
                row.getSpuName(),
                row.getColor(),
                row.getSize(),
                row.getGrossQuantity() != null ? row.getGrossQuantity() : 0,
                row.getReturnedQuantity() != null ? row.getReturnedQuantity() : 0,
                row.getNetQuantity() != null ? row.getNetQuantity() : 0
        );
    }

    private BigDecimal scaleMoney(BigDecimal value) {
        if (value == null) {
            return ZERO_MONEY;
        }
        return value.setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
    }

    private static final class DailyAccumulator {
        private long orderCount = 0L;
        private BigDecimal revenue = BigDecimal.ZERO;
        private BigDecimal grossProfit = BigDecimal.ZERO;
    }
}
