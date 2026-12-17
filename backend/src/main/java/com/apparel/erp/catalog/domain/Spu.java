package com.apparel.erp.catalog.domain;

import lombok.Data;

import java.time.Instant;

@Data
public class Spu {
    private Long id;
    private String spuCode;
    private String name;
    private String category;
    private String description;
    private String imageUrl;
    private Boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;
}
