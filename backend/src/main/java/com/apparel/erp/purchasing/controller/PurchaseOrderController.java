package com.apparel.erp.purchasing.controller;

import com.apparel.erp.common.response.ApiResponse;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.security.AuthenticatedUser;
import com.apparel.erp.purchasing.domain.PurchaseOrderStatus;
import com.apparel.erp.purchasing.dto.CreatePurchaseOrderRequest;
import com.apparel.erp.purchasing.dto.CreatePurchasePaymentRequest;
import com.apparel.erp.purchasing.dto.PurchaseOrderCreditOffsetRequest;
import com.apparel.erp.purchasing.dto.PurchaseOrderDetailResponse;
import com.apparel.erp.purchasing.dto.PurchaseOrderSummaryResponse;
import com.apparel.erp.purchasing.dto.PurchasePaymentResponse;
import com.apparel.erp.purchasing.dto.ReversePurchaseOrderCreditOffsetRequest;
import com.apparel.erp.purchasing.dto.SupplierCreditLedgerItemResponse;
import com.apparel.erp.purchasing.dto.VoidPurchaseOrderRequest;
import com.apparel.erp.purchasing.service.PurchaseOrderService;
import com.apparel.erp.purchasing.service.PurchasePaymentService;
import com.apparel.erp.purchasing.service.SupplierCreditService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/purchase-orders")
@RequiredArgsConstructor
public class PurchaseOrderController {

    private final PurchaseOrderService purchaseOrderService;
    private final PurchasePaymentService purchasePaymentService;
    private final SupplierCreditService supplierCreditService;

    @GetMapping
    public ApiResponse<PageResponse<PurchaseOrderSummaryResponse>> listPurchaseOrders(
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(purchaseOrderService.listPurchaseOrders(
                supplierId, status, keyword, startDate, endDate, page, size));
    }

    @GetMapping("/{poId}")
    public ApiResponse<PurchaseOrderDetailResponse> getPurchaseOrderDetail(@PathVariable Long poId) {
        return ApiResponse.ok(purchaseOrderService.getPurchaseOrderDetail(poId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<PurchaseOrderDetailResponse> createPurchaseOrder(
            @Valid @RequestBody CreatePurchaseOrderRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(purchaseOrderService.createAndPostPurchaseOrder(request, principal.getId()));
    }

    @PostMapping("/{poId}/void")
    public ApiResponse<PurchaseOrderDetailResponse> voidPurchaseOrder(
            @PathVariable Long poId,
            @Valid @RequestBody(required = false) VoidPurchaseOrderRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(purchaseOrderService.voidPurchaseOrder(poId, request, principal.getId()));
    }

    @PostMapping("/{poId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<PurchasePaymentResponse> createPayment(
            @PathVariable Long poId,
            @Valid @RequestBody CreatePurchasePaymentRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(purchasePaymentService.createPayment(poId, request, principal.getId()));
    }

    @PostMapping("/{poId}/credit-offset")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SupplierCreditLedgerItemResponse> offsetWithCredit(
            @PathVariable Long poId,
            @Valid @RequestBody PurchaseOrderCreditOffsetRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(supplierCreditService.offsetPurchaseOrder(poId, request, principal.getId()));
    }

    @PostMapping("/{poId}/credit-offset/reverse")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SupplierCreditLedgerItemResponse> reverseCreditOffset(
            @PathVariable Long poId,
            @Valid @RequestBody(required = false) ReversePurchaseOrderCreditOffsetRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(supplierCreditService.reversePurchaseOrderOffset(poId, request, principal.getId()));
    }
}
