-- =============================================================================
-- Flyway Migration: V3__add_product_images.sql
-- Purpose: Add optional local product image URL columns to spus and skus
-- =============================================================================

SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
GO

ALTER TABLE dbo.spus
    ADD image_url NVARCHAR(500) NULL;
GO

ALTER TABLE dbo.skus
    ADD image_url NVARCHAR(500) NULL;
GO
