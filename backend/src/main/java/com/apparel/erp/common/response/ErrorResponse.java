package com.apparel.erp.common.response;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public record ErrorResponse(
        boolean success,
        ErrorDetail error,
        OffsetDateTime timestamp
) {

    public record ErrorDetail(
            String code,
            String message,
            Object details
    ) {
    }

    public static ErrorResponse of(String code, String message, Object details) {
        return new ErrorResponse(
                false,
                new ErrorDetail(code, message, details),
                OffsetDateTime.now(ZoneOffset.UTC)
        );
    }

    public static ErrorResponse of(String code, String message) {
        return of(code, message, null);
    }
}
