package com.apparel.erp.purchasing.controller;

import com.apparel.erp.common.response.ApiResponse;
import com.apparel.erp.purchasing.dto.PurchasePaymentResponse;
import com.apparel.erp.purchasing.dto.ReconcilePurchasePaymentRequest;
import com.apparel.erp.purchasing.service.PurchasePaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/purchase-payments")
@RequiredArgsConstructor
public class PurchasePaymentController {

    private final PurchasePaymentService purchasePaymentService;

    @PostMapping("/{paymentId}/reconcile")
    public ApiResponse<PurchasePaymentResponse> reconcilePayment(
            @PathVariable Long paymentId,
            @Valid @RequestBody(required = false) ReconcilePurchasePaymentRequest request) {
        return ApiResponse.ok(purchasePaymentService.reconcilePayment(paymentId, request));
    }

    @PostMapping("/{paymentId}/void")
    public ApiResponse<PurchasePaymentResponse> voidPayment(@PathVariable Long paymentId) {
        return ApiResponse.ok(purchasePaymentService.voidPayment(paymentId));
    }
}
