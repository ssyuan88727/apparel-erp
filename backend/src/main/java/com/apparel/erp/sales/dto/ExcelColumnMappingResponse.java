package com.apparel.erp.sales.dto;

import java.time.OffsetDateTime;

public record ExcelColumnMappingResponse(
        Long id,
        String systemFieldKey,
        String excelHeaderName,
        Boolean isRequired,
        OffsetDateTime updatedAt
) {
}
