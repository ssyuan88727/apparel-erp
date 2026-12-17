package com.apparel.erp.inventory.dto;

import com.apparel.erp.inventory.domain.AdjustmentReasonType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

public record CreateInventoryAdjustmentRequest(
        @NotNull(message = "調整原因類型不可為空")
        AdjustmentReasonType reasonType,

        OffsetDateTime adjustedAt,

        @Size(max = 500, message = "備註長度不可超過 500 字元")
        String note,

        @NotEmpty(message = "至少須包含一筆調整明細")
        @Valid
        List<CreateInventoryAdjustmentItemRequest> items
) {
}
