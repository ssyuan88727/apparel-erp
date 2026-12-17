package com.apparel.erp.inventory.controller;

import com.apparel.erp.common.response.ApiResponse;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.security.AuthenticatedUser;
import com.apparel.erp.inventory.domain.AdjustmentReasonType;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentRequest;
import com.apparel.erp.inventory.dto.InventoryAdjustmentResponse;
import com.apparel.erp.inventory.service.InventoryAdjustmentService;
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
@RequestMapping("/api/v1/inventory-adjustments")
@RequiredArgsConstructor
public class InventoryAdjustmentController {

    private final InventoryAdjustmentService inventoryAdjustmentService;

    @GetMapping
    public ApiResponse<PageResponse<InventoryAdjustmentResponse>> listAdjustments(
            @RequestParam(required = false) AdjustmentReasonType reasonType,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(
                inventoryAdjustmentService.listAdjustments(reasonType, keyword, startDate, endDate, page, size));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<InventoryAdjustmentResponse> createAdjustment(
            @Valid @RequestBody CreateInventoryAdjustmentRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(inventoryAdjustmentService.createAndPostAdjustment(request, principal.getId()));
    }
}
