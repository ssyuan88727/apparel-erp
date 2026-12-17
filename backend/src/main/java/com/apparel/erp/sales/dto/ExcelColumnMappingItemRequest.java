package com.apparel.erp.sales.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ExcelColumnMappingItemRequest(
        @NotBlank(message = "系統欄位代碼不可為空")
        @Size(max = 64, message = "系統欄位代碼不可超過 64 字元")
        String systemFieldKey,

        @NotBlank(message = "Excel 欄位標題不可為空")
        @Size(max = 200, message = "Excel 欄位標題不可超過 200 字元")
        String excelHeaderName
) {
}
