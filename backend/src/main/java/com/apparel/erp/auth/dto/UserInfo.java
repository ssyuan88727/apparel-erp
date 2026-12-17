package com.apparel.erp.auth.dto;

public record UserInfo(
        Long id,
        String username,
        String displayName
) {
}
