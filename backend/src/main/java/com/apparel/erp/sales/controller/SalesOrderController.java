package com.apparel.erp.sales.controller;

import com.apparel.erp.common.response.ApiResponse;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.sales.domain.SalesOrderStatus;
import com.apparel.erp.sales.dto.SalesOrderDetailResponse;
import com.apparel.erp.sales.dto.SalesOrderSummaryResponse;
import com.apparel.erp.sales.service.SalesOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/sales-orders")
@RequiredArgsConstructor
public class SalesOrderController {

    private final SalesOrderService salesOrderService;

    @GetMapping
    public ApiResponse<PageResponse<SalesOrderSummaryResponse>> listSalesOrders(
            @RequestParam(required = false) SalesOrderStatus status,
            @RequestParam(required = false) String platformOrderNo,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        String effectiveOrderNo = (platformOrderNo != null && !platformOrderNo.isBlank()) ? platformOrderNo : keyword;
        return ApiResponse.ok(salesOrderService.listSalesOrders(
                status, effectiveOrderNo, startDate, endDate, page, size));
    }

    @GetMapping("/{orderId}")
    public ApiResponse<SalesOrderDetailResponse> getSalesOrderDetail(@PathVariable Long orderId) {
        return ApiResponse.ok(salesOrderService.getSalesOrderDetail(orderId));
    }
}
