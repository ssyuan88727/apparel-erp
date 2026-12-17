package com.apparel.erp.common.response;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public record ApiResponse<T>(
        boolean success,
        T data,
        OffsetDateTime timestamp
) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, OffsetDateTime.now(ZoneOffset.UTC));
    }

    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(true, null, OffsetDateTime.now(ZoneOffset.UTC));
    }
}
