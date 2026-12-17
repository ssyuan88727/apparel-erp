package com.apparel.erp.finance.controller;

import com.apparel.erp.common.response.ApiResponse;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.finance.domain.CostVarianceReferenceType;
import com.apparel.erp.finance.domain.CostVarianceType;
import com.apparel.erp.finance.dto.CostVarianceResponse;
import com.apparel.erp.finance.service.CostVarianceService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/cost-variances")
@RequiredArgsConstructor
public class CostVarianceController {

    private final CostVarianceService costVarianceService;

    @GetMapping
    public ApiResponse<PageResponse<CostVarianceResponse>> listCostVariances(
            @RequestParam(required = false) CostVarianceType varianceType,
            @RequestParam(required = false) CostVarianceReferenceType referenceType,
            @RequestParam(required = false) Long referenceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(costVarianceService.listCostVariances(
                varianceType, referenceType, referenceId, startDate, endDate, page, size));
    }
}
