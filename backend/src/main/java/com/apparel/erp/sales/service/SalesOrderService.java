package com.apparel.erp.sales.service;

import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.sequence.DocumentNumberGenerator;
import com.apparel.erp.sales.domain.SalesOrderItemView;
import com.apparel.erp.sales.domain.SalesOrderStatus;
import com.apparel.erp.sales.domain.SalesOrderSummaryRow;
import com.apparel.erp.sales.domain.SalesReturnItemView;
import com.apparel.erp.sales.domain.SalesReturnSummaryRow;
import com.apparel.erp.sales.dto.SalesOrderDetailResponse;
import com.apparel.erp.sales.dto.SalesOrderItemResponse;
import com.apparel.erp.sales.dto.SalesOrderSummaryResponse;
import com.apparel.erp.sales.dto.SalesReturnItemResponse;
import com.apparel.erp.sales.dto.SalesReturnResponse;
import com.apparel.erp.sales.mapper.SalesOrderMapper;
import com.apparel.erp.sales.mapper.SalesReturnMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SalesOrderService {

    private final SalesOrderMapper salesOrderMapper;
    private final SalesReturnMapper salesReturnMapper;

    public PageResponse<SalesOrderSummaryResponse> listSalesOrders(
            SalesOrderStatus status,
            String platformOrderNo,
            LocalDate startDate,
            LocalDate endDate,
            Integer page,
            Integer size) {
        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);
        String statusStr = status != null ? status.name() : null;
        String trimmedOrderNo = trimToNull(platformOrderNo);

        // Convert Asia/Taipei calendar dates to UTC half-open interval [startUtc, endUtc)
        Instant completedStartUtc = startDate != null
                ? startDate.atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant()
                : null;
        Instant completedEndUtc = endDate != null
                ? endDate.plusDays(1).atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant()
                : null;

        long total = salesOrderMapper.countByCondition(statusStr, trimmedOrderNo, completedStartUtc, completedEndUtc);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<SalesOrderSummaryResponse> items = salesOrderMapper.selectPageByCondition(
                        statusStr, trimmedOrderNo, completedStartUtc, completedEndUtc, offset, normalizedSize)
                .stream()
                .map(this::toSummaryResponse)
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    public SalesOrderDetailResponse getSalesOrderDetail(Long orderId) {
        SalesOrderSummaryRow summary = salesOrderMapper.findSummaryById(orderId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SALES_ORDER_NOT_FOUND",
                        "找不到指定的銷售訂單：" + orderId));

        List<SalesOrderItemResponse> items = salesOrderMapper.selectItemViewsByOrderId(orderId)
                .stream()
                .map(this::toItemResponse)
                .toList();

        List<SalesReturnSummaryRow> returnSummaries = salesReturnMapper.selectSummariesBySalesOrderId(orderId);
        List<SalesReturnResponse> salesReturns;
        if (returnSummaries.isEmpty()) {
            salesReturns = Collections.emptyList();
        } else {
            List<Long> returnIds = returnSummaries.stream().map(SalesReturnSummaryRow::getId).toList();
            Map<Long, List<SalesReturnItemResponse>> returnItemsByReturnId = salesReturnMapper
                    .selectItemViewsByReturnIds(returnIds)
                    .stream()
                    .collect(Collectors.groupingBy(
                            SalesReturnItemView::getSalesReturnId,
                            Collectors.mapping(SalesReturnService::toReturnItemResponse, Collectors.toList())
                    ));
            salesReturns = returnSummaries.stream()
                    .map(r -> SalesReturnService.toReturnResponse(
                            r, returnItemsByReturnId.getOrDefault(r.getId(), Collections.emptyList())))
                    .toList();
        }

        return new SalesOrderDetailResponse(
                summary.getId(),
                summary.getPlatformOrderNo(),
                summary.getStatus(),
                toOffsetDateTime(summary.getOrderCreatedAt()),
                toOffsetDateTime(summary.getCompletedAt()),
                summary.getProductTotalAmount(),
                summary.getBuyerShippingFee(),
                summary.getSellerVoucher(),
                summary.getSellerCoinCashback(),
                summary.getTransactionFee(),
                summary.getServiceFee(),
                summary.getPaymentProcessingFee(),
                summary.getReturnShippingFee(),
                summary.getTotalCogs(),
                summary.getGrossProfit(),
                summary.getItemCount(),
                summary.getTotalQuantity(),
                summary.getTotalReturnedQuantity(),
                toOffsetDateTime(summary.getCreatedAt()),
                toOffsetDateTime(summary.getUpdatedAt()),
                items,
                salesReturns
        );
    }

    private SalesOrderSummaryResponse toSummaryResponse(SalesOrderSummaryRow row) {
        return new SalesOrderSummaryResponse(
                row.getId(),
                row.getPlatformOrderNo(),
                row.getStatus(),
                toOffsetDateTime(row.getOrderCreatedAt()),
                toOffsetDateTime(row.getCompletedAt()),
                row.getProductTotalAmount(),
                row.getBuyerShippingFee(),
                row.getSellerVoucher(),
                row.getSellerCoinCashback(),
                row.getTransactionFee(),
                row.getServiceFee(),
                row.getPaymentProcessingFee(),
                row.getReturnShippingFee(),
                row.getTotalCogs(),
                row.getGrossProfit(),
                row.getItemCount(),
                row.getTotalQuantity(),
                row.getTotalReturnedQuantity(),
                toOffsetDateTime(row.getCreatedAt()),
                toOffsetDateTime(row.getUpdatedAt())
        );
    }

    private SalesOrderItemResponse toItemResponse(SalesOrderItemView item) {
        return new SalesOrderItemResponse(
                item.getId(),
                item.getSkuId(),
                item.getInternalSkuCode(),
                item.getSpuName(),
                item.getColor(),
                item.getSize(),
                item.getShopeeItemModelCode(),
                item.getShopeeItemName(),
                item.getQuantity(),
                item.getReturnedQuantity(),
                item.getUnitPrice(),
                item.getUnitCostSnapshot()
        );
    }

    private OffsetDateTime toOffsetDateTime(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
