package com.apparel.erp.sales.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record UpdateExcelColumnMappingsRequest(
        @NotEmpty(message = "欄位對照清單不可為空")
        @Valid
        List<ExcelColumnMappingItemRequest> mappings
) {
}
