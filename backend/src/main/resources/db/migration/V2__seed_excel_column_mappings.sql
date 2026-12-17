-- =============================================================================
-- Flyway Migration: V2__seed_excel_column_mappings.sql
-- Purpose: Seed default Shopee Taiwan Excel column header mappings
-- =============================================================================

SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
GO

INSERT INTO dbo.excel_column_mappings (system_field_key, excel_header_name, is_required)
VALUES
    (N'ORDER_NO',               N'訂單編號',           1),
    (N'ORDER_STATUS',           N'訂單狀態',           1),
    (N'ORDER_CREATED_AT',       N'訂單成立日期',        0),
    (N'COMPLETED_AT',           N'訂單完成時間',        1),
    (N'ITEM_ID',                N'商品ID',             1),
    (N'MODEL_ID',               N'規格ID',             1),
    (N'ITEM_NAME',              N'商品名稱',           1),
    (N'MODEL_NAME',             N'商品選項名稱',        1),
    (N'QTY_ORDERED',            N'數量',               1),
    (N'QTY_RETURNED',           N'退貨數量',           1),
    (N'UNIT_PRICE',             N'商品活動價格',        1),
    (N'PRODUCT_TOTAL',          N'商品總價',           1),
    (N'BUYER_SHIPPING_FEE',     N'買家支付運費',        1),
    (N'SELLER_VOUCHER',         N'賣家負擔優惠券',      1),
    (N'SELLER_COIN_CASHBACK',   N'賣家負擔蝦幣回饋券',  1),
    (N'TRANSACTION_FEE',        N'成交手續費',          1),
    (N'SERVICE_FEE',            N'其他服務費',          1),
    (N'PAYMENT_PROCESSING_FEE', N'金流與系統處理費',    1),
    (N'RETURN_SHIPPING_FEE',    N'退貨運費',           1);
GO
