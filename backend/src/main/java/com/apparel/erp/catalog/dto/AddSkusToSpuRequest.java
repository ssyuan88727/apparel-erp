package com.apparel.erp.catalog.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record AddSkusToSpuRequest(
        @NotEmpty(message = "至少須提供一筆 SKU")
        @Valid
        List<CreateSkuItemRequest> skus
) {
}
