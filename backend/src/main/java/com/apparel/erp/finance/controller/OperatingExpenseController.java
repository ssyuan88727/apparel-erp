package com.apparel.erp.finance.controller;

import com.apparel.erp.common.response.ApiResponse;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.security.AuthenticatedUser;
import com.apparel.erp.finance.domain.OperatingExpenseType;
import com.apparel.erp.finance.dto.CreateOperatingExpenseRequest;
import com.apparel.erp.finance.dto.OperatingExpenseResponse;
import com.apparel.erp.finance.service.OperatingExpenseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/operating-expenses")
@RequiredArgsConstructor
public class OperatingExpenseController {

    private final OperatingExpenseService operatingExpenseService;

    @GetMapping
    public ApiResponse<PageResponse<OperatingExpenseResponse>> listExpenses(
            @RequestParam(required = false) OperatingExpenseType expenseType,
            @RequestParam(required = false) Long purchaseOrderId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(operatingExpenseService.listExpenses(
                expenseType, purchaseOrderId, keyword, startDate, endDate, page, size));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<OperatingExpenseResponse> createExpense(
            @Valid @RequestBody CreateOperatingExpenseRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(operatingExpenseService.createExpense(request, principal.getId()));
    }
}
