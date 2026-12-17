package com.apparel.erp.catalog.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateStatusRequest(
        @NotNull(message = "啟用狀態不可為空")
        Boolean isActive
) {
}
