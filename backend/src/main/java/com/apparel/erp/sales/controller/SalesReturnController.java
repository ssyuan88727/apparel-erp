package com.apparel.erp.sales.controller;

import com.apparel.erp.common.response.ApiResponse;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.security.AuthenticatedUser;
import com.apparel.erp.sales.domain.SalesReturnStatus;
import com.apparel.erp.sales.dto.InspectSalesReturnRequest;
import com.apparel.erp.sales.dto.SalesReturnResponse;
import com.apparel.erp.sales.service.SalesReturnService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/sales-returns")
@RequiredArgsConstructor
public class SalesReturnController {

    private final SalesReturnService salesReturnService;

    @GetMapping
    public ApiResponse<PageResponse<SalesReturnResponse>> listSalesReturns(
            @RequestParam(required = false) SalesReturnStatus status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(salesReturnService.listSalesReturns(
                status, keyword, startDate, endDate, page, size));
    }

    @PostMapping("/{returnId}/inspect")
    public ApiResponse<SalesReturnResponse> inspectSalesReturn(
            @PathVariable Long returnId,
            @Valid @RequestBody InspectSalesReturnRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(salesReturnService.inspectSalesReturn(returnId, request, principal.getId()));
    }
}
