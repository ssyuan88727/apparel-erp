package com.apparel.erp.catalog.controller;

import com.apparel.erp.catalog.dto.AddSkusToSpuRequest;
import com.apparel.erp.catalog.dto.SkuResponse;
import com.apparel.erp.catalog.dto.SpuBatchMatrixRequest;
import com.apparel.erp.catalog.dto.SpuResponse;
import com.apparel.erp.catalog.dto.UpdateSpuRequest;
import com.apparel.erp.catalog.service.SpuService;
import com.apparel.erp.common.response.ApiResponse;
import com.apparel.erp.common.response.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/spus")
@RequiredArgsConstructor
public class SpuController {

    private final SpuService spuService;

    @GetMapping
    public ApiResponse<PageResponse<SpuResponse>> listSpus(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean isActive,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(spuService.listSpus(keyword, isActive, page, size));
    }

    @PostMapping("/batch-matrix")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SpuResponse> createSpuBatchMatrix(@Valid @RequestBody SpuBatchMatrixRequest request) {
        return ApiResponse.ok(spuService.createSpuBatchMatrix(request));
    }

    @PutMapping("/{spuId}")
    public ApiResponse<SpuResponse> updateSpu(
            @PathVariable Long spuId,
            @Valid @RequestBody UpdateSpuRequest request) {
        return ApiResponse.ok(spuService.updateSpu(spuId, request));
    }

    @PostMapping("/{spuId}/skus")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<List<SkuResponse>> addSkusToSpu(
            @PathVariable Long spuId,
            @Valid @RequestBody AddSkusToSpuRequest request) {
        return ApiResponse.ok(spuService.addSkusToSpu(spuId, request));
    }
}
