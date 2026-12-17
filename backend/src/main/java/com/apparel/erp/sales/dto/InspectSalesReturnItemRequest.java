package com.apparel.erp.sales.dto;

import com.apparel.erp.sales.domain.DefectiveDisposition;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record InspectSalesReturnItemRequest(
        @NotNull(message = "銷退明細 ID 不可為空")
        Long itemId,

        @NotNull(message = "良品數量不可為空")
        @Min(value = 0, message = "良品數量不可小於 0")
        Integer goodQty,

        @NotNull(message = "瑕疵品數量不可為空")
        @Min(value = 0, message = "瑕疵品數量不可小於 0")
        Integer defectiveQty,

        DefectiveDisposition defectiveDisposition
) {
}
