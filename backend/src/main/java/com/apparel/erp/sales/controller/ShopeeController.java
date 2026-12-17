package com.apparel.erp.sales.controller;

import com.apparel.erp.common.response.ApiResponse;
import com.apparel.erp.common.security.AuthenticatedUser;
import com.apparel.erp.sales.dto.ExcelColumnMappingResponse;
import com.apparel.erp.sales.dto.ShopeeImportSummaryResponse;
import com.apparel.erp.sales.dto.UpdateExcelColumnMappingsRequest;
import com.apparel.erp.sales.service.ExcelColumnMappingService;
import com.apparel.erp.sales.service.ShopeeImportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/shopee")
@RequiredArgsConstructor
public class ShopeeController {

    private final ExcelColumnMappingService excelColumnMappingService;
    private final ShopeeImportService shopeeImportService;

    @GetMapping("/column-mappings")
    public ApiResponse<List<ExcelColumnMappingResponse>> listColumnMappings() {
        return ApiResponse.ok(excelColumnMappingService.listMappings());
    }

    @PutMapping("/column-mappings")
    public ApiResponse<List<ExcelColumnMappingResponse>> updateColumnMappings(
            @Valid @RequestBody UpdateExcelColumnMappingsRequest request) {
        return ApiResponse.ok(excelColumnMappingService.updateMappings(request));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ShopeeImportSummaryResponse> importExcel(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "password", required = false) String password,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ApiResponse.ok(shopeeImportService.importShopeeExcel(file, password, principal.getId()));
    }
}
