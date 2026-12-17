package com.apparel.erp.catalog.controller;

import com.apparel.erp.catalog.dto.SkuLookupItem;
import com.apparel.erp.catalog.dto.SkuResponse;
import com.apparel.erp.catalog.dto.UpdateSkuImageRequest;
import com.apparel.erp.catalog.dto.UpdateStatusRequest;
import com.apparel.erp.catalog.service.SpuService;
import com.apparel.erp.common.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/skus")
@RequiredArgsConstructor
public class SkuController {

    private final SpuService spuService;

    @PatchMapping("/{skuId}/status")
    public ApiResponse<SkuResponse> updateSkuStatus(
            @PathVariable Long skuId,
            @Valid @RequestBody UpdateStatusRequest request) {
        return ApiResponse.ok(spuService.updateSkuStatus(skuId, request));
    }

    @PatchMapping("/{skuId}/image")
    public ApiResponse<SkuResponse> updateSkuImage(
            @PathVariable Long skuId,
            @Valid @RequestBody UpdateSkuImageRequest request) {
        return ApiResponse.ok(spuService.updateSkuImage(skuId, request));
    }

    @GetMapping("/lookup")
    public ApiResponse<List<SkuLookupItem>> lookupSkus(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Integer limit) {
        return ApiResponse.ok(spuService.lookupSkus(q, supplierId, limit));
    }
}
