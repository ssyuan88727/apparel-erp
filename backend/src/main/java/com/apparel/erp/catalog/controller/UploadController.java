package com.apparel.erp.catalog.controller;

import com.apparel.erp.catalog.dto.UploadImageResponse;
import com.apparel.erp.catalog.service.ProductImageUploadService;
import com.apparel.erp.common.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/uploads")
@RequiredArgsConstructor
public class UploadController {

    private final ProductImageUploadService productImageUploadService;

    @PostMapping(value = "/product-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<UploadImageResponse> uploadProductImage(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(productImageUploadService.uploadProductImage(file));
    }
}
