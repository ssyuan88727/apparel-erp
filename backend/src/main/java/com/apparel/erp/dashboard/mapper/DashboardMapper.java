package com.apparel.erp.dashboard.mapper;

import com.apparel.erp.dashboard.domain.CompletedOrderMetricRow;
import com.apparel.erp.dashboard.domain.MonthlyCompletedSalesStats;
import com.apparel.erp.dashboard.domain.PendingTransferPaymentStats;
import com.apparel.erp.dashboard.domain.TopSellingSkuRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

@Mapper
public interface DashboardMapper {

    long countShortageSkus();

    long countPendingInspectionReturns();

    PendingTransferPaymentStats selectPendingTransferPaymentStats();

    MonthlyCompletedSalesStats selectCompletedSalesStats(
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc
    );

    List<CompletedOrderMetricRow> selectCompletedOrderMetrics(
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc
    );

    List<TopSellingSkuRow> selectTopSellingSkusByNetQty(
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc,
            @Param("limit") int limit
    );
}
