package com.apparel.erp.auth.domain;

import lombok.Data;

import java.time.Instant;

@Data
public class User {
    private Long id;
    private String username;
    private String passwordHash;
    private String displayName;
    private Boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;
}
