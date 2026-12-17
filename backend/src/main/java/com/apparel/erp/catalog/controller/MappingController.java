package com.apparel.erp.catalog.controller;

import com.apparel.erp.catalog.dto.CreateShopeeSkuMappingRequest;
import com.apparel.erp.catalog.dto.CreateSupplierSkuMappingRequest;
import com.apparel.erp.catalog.dto.PatchShopeeSkuMappingRequest;
import com.apparel.erp.catalog.dto.PatchSupplierSkuMappingRequest;
import com.apparel.erp.catalog.dto.ShopeeSkuMappingResponse;
import com.apparel.erp.catalog.dto.SupplierSkuMappingResponse;
import com.apparel.erp.catalog.service.MappingService;
import com.apparel.erp.common.response.ApiResponse;
import com.apparel.erp.common.response.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/mappings")
@RequiredArgsConstructor
public class MappingController {

    private final MappingService mappingService;

    @GetMapping("/supplier-skus")
    public ApiResponse<PageResponse<SupplierSkuMappingResponse>> listSupplierSkuMappings(
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Long skuId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean isActive,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(
                mappingService.listSupplierSkuMappings(supplierId, skuId, keyword, isActive, page, size));
    }

    @PostMapping("/supplier-skus")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SupplierSkuMappingResponse> createSupplierSkuMapping(
            @Valid @RequestBody CreateSupplierSkuMappingRequest request) {
        return ApiResponse.ok(mappingService.createSupplierSkuMapping(request));
    }

    @PatchMapping("/supplier-skus/{mappingId}")
    public ApiResponse<SupplierSkuMappingResponse> patchSupplierSkuMapping(
            @PathVariable Long mappingId,
            @Valid @RequestBody PatchSupplierSkuMappingRequest request) {
        return ApiResponse.ok(mappingService.patchSupplierSkuMapping(mappingId, request));
    }

    @GetMapping("/shopee")
    public ApiResponse<PageResponse<ShopeeSkuMappingResponse>> listShopeeSkuMappings(
            @RequestParam(required = false) Long skuId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean isActive,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(
                mappingService.listShopeeSkuMappings(skuId, keyword, isActive, page, size));
    }

    @PostMapping("/shopee")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ShopeeSkuMappingResponse> createShopeeSkuMapping(
            @Valid @RequestBody CreateShopeeSkuMappingRequest request) {
        return ApiResponse.ok(mappingService.createShopeeSkuMapping(request));
    }

    @PatchMapping("/shopee/{mappingId}")
    public ApiResponse<ShopeeSkuMappingResponse> patchShopeeSkuMapping(
            @PathVariable Long mappingId,
            @Valid @RequestBody PatchShopeeSkuMappingRequest request) {
        return ApiResponse.ok(mappingService.patchShopeeSkuMapping(mappingId, request));
    }
}
