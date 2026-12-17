package com.apparel.erp.purchasing.controller;

import com.apparel.erp.common.response.ApiResponse;
import com.apparel.erp.common.security.AuthenticatedUser;
import com.apparel.erp.purchasing.domain.SupplierCreditEntryType;
import com.apparel.erp.purchasing.dto.ManualSupplierCreditRequest;
import com.apparel.erp.purchasing.dto.SupplierCreditLedgerItemResponse;
import com.apparel.erp.purchasing.dto.SupplierCreditLedgerPageResponse;
import com.apparel.erp.purchasing.service.SupplierCreditService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

@RestController
@RequestMapping("/api/v1/suppliers/{supplierId}/credit-ledger")
@RequiredArgsConstructor
public class SupplierCreditController {

    private final SupplierCreditService supplierCreditService;

    @GetMapping
    public ApiResponse<SupplierCreditLedgerPageResponse> listSupplierCreditLedger(
            @PathVariable Long supplierId,
            @RequestParam(required = false) SupplierCreditEntryType entryType,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(supplierCreditService.listSupplierCreditLedger(supplierId, entryType, page, size));
    }

    @PostMapping("/manual")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SupplierCreditLedgerItemResponse> recordManualCreditEntry(
            @PathVariable Long supplierId,
            @Valid @RequestBody ManualSupplierCreditRequest request,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(supplierCreditService.recordManualEntry(supplierId, request, principal.getId()));
    }
}
