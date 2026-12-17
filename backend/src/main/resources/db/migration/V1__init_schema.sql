-- =============================================================================
-- Flyway Migration: V1__init_schema.sql
-- Project: 服飾零售業進銷存 ERP 系統 (v1.0 最終定案版)
-- Target DB: Microsoft SQL Server
-- =============================================================================

SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
GO

-- =============================================================================
-- 0. 單據編號原生序列（無鎖取號，避免併發單號碰撞）
-- =============================================================================

CREATE SEQUENCE dbo.seq_po_no              AS BIGINT START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE dbo.seq_payment_no         AS BIGINT START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE dbo.seq_purchase_return_no AS BIGINT START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE dbo.seq_adjustment_no      AS BIGINT START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE dbo.seq_expense_no         AS BIGINT START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE dbo.seq_sales_return_no    AS BIGINT START WITH 1 INCREMENT BY 1;
GO

-- =============================================================================
-- 1. 系統管理群組
-- =============================================================================

CREATE TABLE dbo.users (
    id              BIGINT IDENTITY(1,1) NOT NULL,
    username        NVARCHAR(64)         NOT NULL,
    password_hash   NVARCHAR(255)        NOT NULL,
    display_name    NVARCHAR(100)        NOT NULL,
    is_active       BIT                  NOT NULL CONSTRAINT DF_users_is_active DEFAULT (1),
    created_at      DATETIME2(3)         NOT NULL CONSTRAINT DF_users_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at      DATETIME2(3)         NOT NULL CONSTRAINT DF_users_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_users PRIMARY KEY CLUSTERED (id)
);
CREATE UNIQUE NONCLUSTERED INDEX UX_users_username ON dbo.users (username);
GO

-- =============================================================================
-- 2. 商品與映射群組
-- =============================================================================

CREATE TABLE dbo.spus (
    id              BIGINT IDENTITY(1,1) NOT NULL,
    spu_code        NVARCHAR(64)         NOT NULL,
    name            NVARCHAR(200)        NOT NULL,
    category        NVARCHAR(100)        NULL,
    description     NVARCHAR(1000)       NULL,
    is_active       BIT                  NOT NULL CONSTRAINT DF_spus_is_active DEFAULT (1),
    created_at      DATETIME2(3)         NOT NULL CONSTRAINT DF_spus_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at      DATETIME2(3)         NOT NULL CONSTRAINT DF_spus_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_spus PRIMARY KEY CLUSTERED (id)
);
CREATE UNIQUE NONCLUSTERED INDEX UX_spus_spu_code ON dbo.spus (spu_code);
GO

CREATE TABLE dbo.skus (
    id                   BIGINT IDENTITY(1,1) NOT NULL,
    spu_id               BIGINT               NOT NULL,
    internal_sku_code    NVARCHAR(64)         NOT NULL,
    color                NVARCHAR(50)         NOT NULL,
    size                 NVARCHAR(50)         NOT NULL,
    default_retail_price DECIMAL(18, 2)       NULL,
    is_active            BIT                  NOT NULL CONSTRAINT DF_skus_is_active DEFAULT (1),
    created_at           DATETIME2(3)         NOT NULL CONSTRAINT DF_skus_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at           DATETIME2(3)         NOT NULL CONSTRAINT DF_skus_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_skus PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_skus_spu_id FOREIGN KEY (spu_id) REFERENCES dbo.spus (id) ON DELETE NO ACTION
);
CREATE UNIQUE NONCLUSTERED INDEX UX_skus_internal_sku_code ON dbo.skus (internal_sku_code);
CREATE UNIQUE NONCLUSTERED INDEX UX_skus_spu_color_size ON dbo.skus (spu_id, color, size);
CREATE NONCLUSTERED INDEX IX_skus_spu_id ON dbo.skus (spu_id) INCLUDE (internal_sku_code, color, size, is_active);
GO

-- 與 skus 1:1 關聯，專責高併發悲觀鎖定與即時庫存成本
CREATE TABLE dbo.sku_inventories (
    sku_id          BIGINT          NOT NULL,
    on_hand         INT             NOT NULL CONSTRAINT DF_sku_inventories_on_hand DEFAULT (0),
    reserved        INT             NOT NULL CONSTRAINT DF_sku_inventories_reserved DEFAULT (0),
    avg_unit_cost   DECIMAL(18, 4)  NOT NULL CONSTRAINT DF_sku_inventories_avg_unit_cost DEFAULT (0.0000),
    updated_at      DATETIME2(3)    NOT NULL CONSTRAINT DF_sku_inventories_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_sku_inventories PRIMARY KEY CLUSTERED (sku_id),
    CONSTRAINT FK_sku_inventories_sku_id FOREIGN KEY (sku_id) REFERENCES dbo.skus (id) ON DELETE NO ACTION,
    CONSTRAINT CK_sku_inventories_on_hand_non_negative CHECK (on_hand >= 0),
    CONSTRAINT CK_sku_inventories_reserved_non_negative CHECK (reserved >= 0),
    CONSTRAINT CK_sku_inventories_avg_cost_non_negative CHECK (avg_unit_cost >= 0)
);
GO

CREATE TABLE dbo.suppliers (
    id              BIGINT IDENTITY(1,1) NOT NULL,
    supplier_code   NVARCHAR(64)         NOT NULL,
    name            NVARCHAR(200)        NOT NULL,
    contact_name    NVARCHAR(100)        NULL,
    phone           NVARCHAR(50)         NULL,
    bank_account    NVARCHAR(200)        NULL,
    note            NVARCHAR(500)        NULL,
    is_active       BIT                  NOT NULL CONSTRAINT DF_suppliers_is_active DEFAULT (1),
    created_at      DATETIME2(3)         NOT NULL CONSTRAINT DF_suppliers_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at      DATETIME2(3)         NOT NULL CONSTRAINT DF_suppliers_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_suppliers PRIMARY KEY CLUSTERED (id)
);
CREATE UNIQUE NONCLUSTERED INDEX UX_suppliers_supplier_code ON dbo.suppliers (supplier_code);
GO

-- 廠商貨號映射表（多對多）
CREATE TABLE dbo.supplier_sku_mappings (
    id                       BIGINT IDENTITY(1,1) NOT NULL,
    supplier_id              BIGINT               NOT NULL,
    sku_id                   BIGINT               NOT NULL,
    supplier_sku_code        NVARCHAR(100)        NOT NULL,
    reference_purchase_price DECIMAL(18, 2)       NULL,
    is_active                BIT                  NOT NULL CONSTRAINT DF_supplier_sku_mappings_is_active DEFAULT (1),
    created_at               DATETIME2(3)         NOT NULL CONSTRAINT DF_supplier_sku_mappings_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at               DATETIME2(3)         NOT NULL CONSTRAINT DF_supplier_sku_mappings_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_supplier_sku_mappings PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_supplier_sku_mappings_supplier_id FOREIGN KEY (supplier_id) REFERENCES dbo.suppliers (id) ON DELETE NO ACTION,
    CONSTRAINT FK_supplier_sku_mappings_sku_id FOREIGN KEY (sku_id) REFERENCES dbo.skus (id) ON DELETE NO ACTION
);
-- 同一廠商下同一個廠商貨號與 SKU 組合不可重複
CREATE UNIQUE NONCLUSTERED INDEX UX_supplier_sku_mappings_unique
    ON dbo.supplier_sku_mappings (supplier_id, sku_id, supplier_sku_code);
-- 支援前端「輸入廠商貨號反查內部 SKU」快速檢索
CREATE NONCLUSTERED INDEX IX_supplier_sku_mappings_code_lookup
    ON dbo.supplier_sku_mappings (supplier_sku_code) INCLUDE (supplier_id, sku_id, reference_purchase_price, is_active);
CREATE NONCLUSTERED INDEX IX_supplier_sku_mappings_sku_id
    ON dbo.supplier_sku_mappings (sku_id) INCLUDE (supplier_id, supplier_sku_code, is_active);
GO

-- 蝦皮商品編碼映射表 (商品ID_規格ID -> 內部 SKU)
CREATE TABLE dbo.shopee_sku_mappings (
    id                      BIGINT IDENTITY(1,1) NOT NULL,
    shopee_item_model_code  NVARCHAR(128)        NOT NULL, -- 格式: {商品ID}_{規格ID}
    shopee_item_name        NVARCHAR(500)        NULL,     -- 保留原始蝦皮品名（含 Emoji）供核對
    shopee_model_name       NVARCHAR(200)        NULL,
    sku_id                  BIGINT               NOT NULL,
    is_active               BIT                  NOT NULL CONSTRAINT DF_shopee_sku_mappings_is_active DEFAULT (1),
    created_at              DATETIME2(3)         NOT NULL CONSTRAINT DF_shopee_sku_mappings_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at              DATETIME2(3)         NOT NULL CONSTRAINT DF_shopee_sku_mappings_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_shopee_sku_mappings PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_shopee_sku_mappings_sku_id FOREIGN KEY (sku_id) REFERENCES dbo.skus (id) ON DELETE NO ACTION
);
CREATE UNIQUE NONCLUSTERED INDEX UX_shopee_sku_mappings_code
    ON dbo.shopee_sku_mappings (shopee_item_model_code);
CREATE NONCLUSTERED INDEX IX_shopee_sku_mappings_sku_id
    ON dbo.shopee_sku_mappings (sku_id);
GO

-- =============================================================================
-- 3. 庫存流水與盤點調整群組
-- =============================================================================

-- Append-Only 庫存異動流水帳（嚴禁 UPDATE / DELETE）
CREATE TABLE dbo.inventory_ledger (
    id                      BIGINT IDENTITY(1,1) NOT NULL,
    sku_id                  BIGINT               NOT NULL,
    change_type             NVARCHAR(40)         NOT NULL,
    -- 允許值: PURCHASE_IN, PURCHASE_VOID_OUT, PURCHASE_RETURN_OUT,
    --         ADJUSTMENT_SURPLUS, ADJUSTMENT_DEFICIT, ADJUSTMENT_SCRAP,
    --         SALES_RESERVE, SALES_UNRESERVE, SALES_SHIP_OUT, SALES_RETURN_GOOD_IN
    reference_type          NVARCHAR(40)         NOT NULL,
    -- 允許值: PURCHASE_ORDER, PURCHASE_RETURN, INVENTORY_ADJUSTMENT, SALES_ORDER, SALES_RETURN
    reference_id            BIGINT               NOT NULL,
    on_hand_before          INT                  NOT NULL,
    on_hand_delta           INT                  NOT NULL,
    on_hand_after           INT                  NOT NULL,
    reserved_before         INT                  NOT NULL,
    reserved_delta          INT                  NOT NULL,
    reserved_after          INT                  NOT NULL,
    avg_unit_cost_before    DECIMAL(18, 4)       NOT NULL,
    transaction_unit_cost   DECIMAL(18, 4)       NOT NULL, -- 本次入庫或出庫所依據的單位成本
    avg_unit_cost_after     DECIMAL(18, 4)       NOT NULL,
    note                    NVARCHAR(500)        NULL,
    created_by              BIGINT               NOT NULL,
    created_at              DATETIME2(3)         NOT NULL CONSTRAINT DF_inventory_ledger_created_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_inventory_ledger PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_inventory_ledger_sku_id FOREIGN KEY (sku_id) REFERENCES dbo.skus (id) ON DELETE NO ACTION,
    CONSTRAINT FK_inventory_ledger_created_by FOREIGN KEY (created_by) REFERENCES dbo.users (id) ON DELETE NO ACTION
);
CREATE NONCLUSTERED INDEX IX_inventory_ledger_sku_created
    ON dbo.inventory_ledger (sku_id, created_at DESC);
CREATE NONCLUSTERED INDEX IX_inventory_ledger_ref
    ON dbo.inventory_ledger (reference_type, reference_id);
GO

CREATE TABLE dbo.inventory_adjustments (
    id              BIGINT IDENTITY(1,1) NOT NULL,
    adjustment_no   NVARCHAR(64)         NOT NULL,
    reason_type     NVARCHAR(30)         NOT NULL, -- SURPLUS, DEFICIT, SCRAP
    status          NVARCHAR(20)         NOT NULL, -- POSTED（已過帳禁止編輯）
    adjusted_at     DATETIME2(3)         NOT NULL,
    note            NVARCHAR(500)        NULL,
    created_by      BIGINT               NOT NULL,
    created_at      DATETIME2(3)         NOT NULL CONSTRAINT DF_inventory_adjustments_created_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_inventory_adjustments PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_inventory_adjustments_created_by FOREIGN KEY (created_by) REFERENCES dbo.users (id) ON DELETE NO ACTION,
    CONSTRAINT CK_inventory_adjustments_reason CHECK (reason_type IN (N'SURPLUS', N'DEFICIT', N'SCRAP')),
    CONSTRAINT CK_inventory_adjustments_status CHECK (status IN (N'POSTED'))
);
CREATE UNIQUE NONCLUSTERED INDEX UX_inventory_adjustments_no ON dbo.inventory_adjustments (adjustment_no);
CREATE NONCLUSTERED INDEX IX_inventory_adjustments_adjusted_at ON dbo.inventory_adjustments (adjusted_at DESC);
GO

CREATE TABLE dbo.inventory_adjustment_items (
    id                  BIGINT IDENTITY(1,1) NOT NULL,
    adjustment_id       BIGINT               NOT NULL,
    sku_id              BIGINT               NOT NULL,
    quantity            INT                  NOT NULL, -- 恆為正數，依表頭 reason_type 決定加減
    unit_cost_snapshot  DECIMAL(18, 4)       NOT NULL, -- SURPLUS 必填或帶入；DEFICIT/SCRAP 記錄當下 avg_unit_cost
    note                NVARCHAR(300)        NULL,
    CONSTRAINT PK_inventory_adjustment_items PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_inv_adj_items_adjustment_id FOREIGN KEY (adjustment_id) REFERENCES dbo.inventory_adjustments (id) ON DELETE NO ACTION,
    CONSTRAINT FK_inv_adj_items_sku_id FOREIGN KEY (sku_id) REFERENCES dbo.skus (id) ON DELETE NO ACTION,
    CONSTRAINT CK_inv_adj_items_qty_positive CHECK (quantity > 0),
    CONSTRAINT CK_inv_adj_items_unit_cost_non_neg CHECK (unit_cost_snapshot >= 0)
);
CREATE UNIQUE NONCLUSTERED INDEX UX_inv_adj_items_adj_sku ON dbo.inventory_adjustment_items (adjustment_id, sku_id);
CREATE NONCLUSTERED INDEX IX_inv_adj_items_adjustment_id ON dbo.inventory_adjustment_items (adjustment_id);
GO

-- =============================================================================
-- 4. 採購、退貨、付款、儲值金帳本、費用與價差群組
-- =============================================================================

CREATE TABLE dbo.purchase_orders (
    id                  BIGINT IDENTITY(1,1) NOT NULL,
    po_no               NVARCHAR(64)         NOT NULL,
    supplier_id         BIGINT               NOT NULL,
    status              NVARCHAR(20)         NOT NULL, -- POSTED, VOIDED
    total_amount        DECIMAL(18, 2)       NOT NULL, -- 單據總應付金額
    purchased_at        DATETIME2(3)         NOT NULL,
    note                NVARCHAR(500)        NULL,
    voided_at           DATETIME2(3)         NULL,
    void_reason         NVARCHAR(500)        NULL,
    created_by          BIGINT               NOT NULL,
    created_at          DATETIME2(3)         NOT NULL CONSTRAINT DF_purchase_orders_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at          DATETIME2(3)         NOT NULL CONSTRAINT DF_purchase_orders_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_purchase_orders PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_purchase_orders_supplier_id FOREIGN KEY (supplier_id) REFERENCES dbo.suppliers (id) ON DELETE NO ACTION,
    CONSTRAINT FK_purchase_orders_created_by FOREIGN KEY (created_by) REFERENCES dbo.users (id) ON DELETE NO ACTION,
    CONSTRAINT CK_purchase_orders_status CHECK (status IN (N'POSTED', N'VOIDED')),
    CONSTRAINT CK_purchase_orders_total_non_neg CHECK (total_amount >= 0)
);
CREATE UNIQUE NONCLUSTERED INDEX UX_purchase_orders_po_no ON dbo.purchase_orders (po_no);
CREATE NONCLUSTERED INDEX IX_purchase_orders_supplier_date ON dbo.purchase_orders (supplier_id, purchased_at DESC);
GO

CREATE TABLE dbo.purchase_order_items (
    id                  BIGINT IDENTITY(1,1) NOT NULL,
    purchase_order_id   BIGINT               NOT NULL,
    sku_id              BIGINT               NOT NULL,
    supplier_sku_code   NVARCHAR(100)        NULL,     -- 下單當下廠商貨號快照
    quantity            INT                  NOT NULL,
    unit_cost           DECIMAL(18, 4)       NOT NULL, -- 進貨單位成本
    line_amount         DECIMAL(18, 2)       NOT NULL, -- 該列小計金額
    CONSTRAINT PK_purchase_order_items PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_po_items_po_id FOREIGN KEY (purchase_order_id) REFERENCES dbo.purchase_orders (id) ON DELETE NO ACTION,
    CONSTRAINT FK_po_items_sku_id FOREIGN KEY (sku_id) REFERENCES dbo.skus (id) ON DELETE NO ACTION,
    CONSTRAINT CK_po_items_qty_positive CHECK (quantity > 0),
    CONSTRAINT CK_po_items_unit_cost_non_neg CHECK (unit_cost >= 0),
    CONSTRAINT CK_po_items_line_amount_non_neg CHECK (line_amount >= 0)
);
CREATE UNIQUE NONCLUSTERED INDEX UX_po_items_po_sku ON dbo.purchase_order_items (purchase_order_id, sku_id);
CREATE NONCLUSTERED INDEX IX_po_items_po_id ON dbo.purchase_order_items (purchase_order_id);
CREATE NONCLUSTERED INDEX IX_po_items_sku_id ON dbo.purchase_order_items (sku_id);
GO

-- 廠商付款與核銷紀錄（現金立即 RECONCILED；匯款先 PENDING_CONFIRMATION 再手動 RECONCILED）
CREATE TABLE dbo.purchase_payments (
    id                  BIGINT IDENTITY(1,1) NOT NULL,
    payment_no          NVARCHAR(64)         NOT NULL,
    purchase_order_id   BIGINT               NOT NULL,
    supplier_id         BIGINT               NOT NULL,
    payment_method      NVARCHAR(30)         NOT NULL, -- CASH, BANK_TRANSFER
    amount              DECIMAL(18, 2)       NOT NULL,
    status              NVARCHAR(30)         NOT NULL, -- PENDING_CONFIRMATION, RECONCILED, VOIDED
    paid_at             DATETIME2(3)         NOT NULL,
    reconciled_at       DATETIME2(3)         NULL,
    voided_at           DATETIME2(3)         NULL,
    note                NVARCHAR(500)        NULL,
    created_by          BIGINT               NOT NULL,
    created_at          DATETIME2(3)         NOT NULL CONSTRAINT DF_purchase_payments_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at          DATETIME2(3)         NOT NULL CONSTRAINT DF_purchase_payments_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_purchase_payments PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_purchase_payments_po_id FOREIGN KEY (purchase_order_id) REFERENCES dbo.purchase_orders (id) ON DELETE NO ACTION,
    CONSTRAINT FK_purchase_payments_supplier_id FOREIGN KEY (supplier_id) REFERENCES dbo.suppliers (id) ON DELETE NO ACTION,
    CONSTRAINT FK_purchase_payments_created_by FOREIGN KEY (created_by) REFERENCES dbo.users (id) ON DELETE NO ACTION,
    CONSTRAINT CK_purchase_payments_method CHECK (payment_method IN (N'CASH', N'BANK_TRANSFER')),
    CONSTRAINT CK_purchase_payments_status CHECK (status IN (N'PENDING_CONFIRMATION', N'RECONCILED', N'VOIDED')),
    CONSTRAINT CK_purchase_payments_amount_positive CHECK (amount > 0)
);
CREATE UNIQUE NONCLUSTERED INDEX UX_purchase_payments_no ON dbo.purchase_payments (payment_no);
CREATE NONCLUSTERED INDEX IX_purchase_payments_po_status ON dbo.purchase_payments (purchase_order_id, status);
CREATE NONCLUSTERED INDEX IX_purchase_payments_supplier_status ON dbo.purchase_payments (supplier_id, status);
GO

CREATE TABLE dbo.purchase_returns (
    id                      BIGINT IDENTITY(1,1) NOT NULL,
    return_no               NVARCHAR(64)         NOT NULL,
    supplier_id             BIGINT               NOT NULL,
    status                  NVARCHAR(20)         NOT NULL, -- POSTED（已過帳禁止編輯）
    credit_refund_amount    DECIMAL(18, 2)       NOT NULL, -- 廠商實際退還儲值金總額
    deducted_inventory_cost DECIMAL(18, 2)       NOT NULL, -- 依當下 avg_unit_cost 扣減之庫存總成本
    returned_at             DATETIME2(3)         NOT NULL,
    note                    NVARCHAR(500)        NULL,
    created_by              BIGINT               NOT NULL,
    created_at              DATETIME2(3)         NOT NULL CONSTRAINT DF_purchase_returns_created_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_purchase_returns PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_purchase_returns_supplier_id FOREIGN KEY (supplier_id) REFERENCES dbo.suppliers (id) ON DELETE NO ACTION,
    CONSTRAINT FK_purchase_returns_created_by FOREIGN KEY (created_by) REFERENCES dbo.users (id) ON DELETE NO ACTION,
    CONSTRAINT CK_purchase_returns_status CHECK (status IN (N'POSTED')),
    CONSTRAINT CK_purchase_returns_refund_non_neg CHECK (credit_refund_amount >= 0),
    CONSTRAINT CK_purchase_returns_deducted_cost_non_neg CHECK (deducted_inventory_cost >= 0)
);
CREATE UNIQUE NONCLUSTERED INDEX UX_purchase_returns_no ON dbo.purchase_returns (return_no);
CREATE NONCLUSTERED INDEX IX_purchase_returns_supplier_date ON dbo.purchase_returns (supplier_id, returned_at DESC);
GO

CREATE TABLE dbo.purchase_return_items (
    id                  BIGINT IDENTITY(1,1) NOT NULL,
    purchase_return_id  BIGINT               NOT NULL,
    sku_id              BIGINT               NOT NULL,
    quantity            INT                  NOT NULL,
    unit_cost_snapshot  DECIMAL(18, 4)       NOT NULL, -- 退貨當下該 SKU 之 avg_unit_cost
    refund_amount       DECIMAL(18, 2)       NOT NULL, -- 該項廠商實際退還儲值金
    CONSTRAINT PK_purchase_return_items PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_pr_items_pr_id FOREIGN KEY (purchase_return_id) REFERENCES dbo.purchase_returns (id) ON DELETE NO ACTION,
    CONSTRAINT FK_pr_items_sku_id FOREIGN KEY (sku_id) REFERENCES dbo.skus (id) ON DELETE NO ACTION,
    CONSTRAINT CK_pr_items_qty_positive CHECK (quantity > 0),
    CONSTRAINT CK_pr_items_unit_cost_non_neg CHECK (unit_cost_snapshot >= 0),
    CONSTRAINT CK_pr_items_refund_non_neg CHECK (refund_amount >= 0)
);
CREATE UNIQUE NONCLUSTERED INDEX UX_pr_items_pr_sku ON dbo.purchase_return_items (purchase_return_id, sku_id);
CREATE NONCLUSTERED INDEX IX_pr_items_pr_id ON dbo.purchase_return_items (purchase_return_id);
GO

-- Append-Only 廠商儲值金不可變動帳本（嚴禁 UPDATE / DELETE；異動前必先鎖定 suppliers 列）
CREATE TABLE dbo.supplier_credit_ledger (
    id              BIGINT IDENTITY(1,1) NOT NULL,
    supplier_id     BIGINT               NOT NULL,
    entry_type      NVARCHAR(30)         NOT NULL,
    -- 允許值: PURCHASE_RETURN (+), PURCHASE_OFFSET (-), VOID_REVERSAL (+),
    --         WITHDRAWAL_WRITEOFF (-), OPENING_BALANCE (+)
    reference_type  NVARCHAR(40)         NULL,     -- PURCHASE_ORDER, PURCHASE_RETURN, MANUAL
    reference_id    BIGINT               NULL,
    amount          DECIMAL(18, 2)       NOT NULL, -- 正數為增加儲值金，負數為扣減儲值金
    balance_after   DECIMAL(18, 2)       NOT NULL, -- 當下結餘快照（須滿足 >= 0）
    note            NVARCHAR(500)        NULL,
    created_by      BIGINT               NOT NULL,
    created_at      DATETIME2(3)         NOT NULL CONSTRAINT DF_supplier_credit_ledger_created_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_supplier_credit_ledger PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_scl_supplier_id FOREIGN KEY (supplier_id) REFERENCES dbo.suppliers (id) ON DELETE NO ACTION,
    CONSTRAINT FK_scl_created_by FOREIGN KEY (created_by) REFERENCES dbo.users (id) ON DELETE NO ACTION,
    CONSTRAINT CK_scl_entry_type CHECK (entry_type IN (
        N'PURCHASE_RETURN', N'PURCHASE_OFFSET', N'VOID_REVERSAL',
        N'WITHDRAWAL_WRITEOFF', N'OPENING_BALANCE'
    )),
    CONSTRAINT CK_scl_amount_sign CHECK (
        (entry_type IN (N'PURCHASE_RETURN', N'VOID_REVERSAL', N'OPENING_BALANCE') AND amount > 0)
        OR (entry_type IN (N'PURCHASE_OFFSET', N'WITHDRAWAL_WRITEOFF') AND amount < 0)
    ),
    CONSTRAINT CK_scl_balance_non_neg CHECK (balance_after >= 0)
);
CREATE NONCLUSTERED INDEX IX_scl_supplier_id_id
    ON dbo.supplier_credit_ledger (supplier_id, id DESC) INCLUDE (amount, balance_after);
CREATE NONCLUSTERED INDEX IX_scl_ref
    ON dbo.supplier_credit_ledger (reference_type, reference_id) INCLUDE (entry_type, amount);
GO

-- 進貨運費與雜費（獨立營業費用，不分攤至 SKU 單位成本）
CREATE TABLE dbo.operating_expenses (
    id                  BIGINT IDENTITY(1,1) NOT NULL,
    expense_no          NVARCHAR(64)         NOT NULL,
    expense_type        NVARCHAR(40)         NOT NULL, -- PURCHASE_SHIPPING, PACKAGING, MISC
    purchase_order_id   BIGINT               NULL,     -- 可選關聯進貨單供追溯
    amount              DECIMAL(18, 2)       NOT NULL,
    incurred_at         DATETIME2(3)         NOT NULL,
    note                NVARCHAR(500)        NULL,
    created_by          BIGINT               NOT NULL,
    created_at          DATETIME2(3)         NOT NULL CONSTRAINT DF_operating_expenses_created_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_operating_expenses PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_op_exp_po_id FOREIGN KEY (purchase_order_id) REFERENCES dbo.purchase_orders (id) ON DELETE NO ACTION,
    CONSTRAINT FK_op_exp_created_by FOREIGN KEY (created_by) REFERENCES dbo.users (id) ON DELETE NO ACTION,
    CONSTRAINT CK_op_exp_amount_positive CHECK (amount > 0)
);
CREATE UNIQUE NONCLUSTERED INDEX UX_operating_expenses_no ON dbo.operating_expenses (expense_no);
CREATE NONCLUSTERED INDEX IX_operating_expenses_date ON dbo.operating_expenses (incurred_at DESC);
GO

-- 成本價差紀錄（進貨退回價差 & 進貨作廢價差，直接歸入當期損益）
CREATE TABLE dbo.cost_variances (
    id                  BIGINT IDENTITY(1,1) NOT NULL,
    variance_type       NVARCHAR(40)         NOT NULL, -- PURCHASE_RETURN_VARIANCE, PURCHASE_VOID_VARIANCE
    reference_type      NVARCHAR(40)         NOT NULL, -- PURCHASE_RETURN, PURCHASE_ORDER
    reference_id        BIGINT               NOT NULL,
    variance_amount     DECIMAL(18, 2)       NOT NULL, -- 正負皆可能
    occurred_at         DATETIME2(3)         NOT NULL,
    note                NVARCHAR(500)        NULL,
    created_by          BIGINT               NOT NULL,
    created_at          DATETIME2(3)         NOT NULL CONSTRAINT DF_cost_variances_created_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_cost_variances PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_cost_variances_created_by FOREIGN KEY (created_by) REFERENCES dbo.users (id) ON DELETE NO ACTION,
    CONSTRAINT CK_cost_variances_type CHECK (variance_type IN (N'PURCHASE_RETURN_VARIANCE', N'PURCHASE_VOID_VARIANCE'))
);
CREATE NONCLUSTERED INDEX IX_cost_variances_date ON dbo.cost_variances (occurred_at DESC);
CREATE NONCLUSTERED INDEX IX_cost_variances_ref ON dbo.cost_variances (reference_type, reference_id);
GO

-- =============================================================================
-- 5. 蝦皮匯入與銷售群組
-- =============================================================================

-- 蝦皮 Excel 欄位標題自訂對照表
CREATE TABLE dbo.excel_column_mappings (
    id                  BIGINT IDENTITY(1,1) NOT NULL,
    system_field_key    NVARCHAR(64)         NOT NULL,
    -- 範例: ORDER_NO, ORDER_STATUS, COMPLETED_AT, ITEM_ID, MODEL_ID, ITEM_NAME, MODEL_NAME,
    --       QTY_ORDERED, QTY_RETURNED, UNIT_PRICE, PRODUCT_TOTAL, BUYER_SHIPPING_FEE,
    --       SELLER_VOUCHER, SELLER_COIN_CASHBACK, TRANSACTION_FEE, SERVICE_FEE,
    --       PAYMENT_PROCESSING_FEE, RETURN_SHIPPING_FEE
    excel_header_name   NVARCHAR(200)        NOT NULL,
    is_required         BIT                  NOT NULL CONSTRAINT DF_excel_col_is_required DEFAULT (1),
    updated_at          DATETIME2(3)         NOT NULL CONSTRAINT DF_excel_col_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_excel_column_mappings PRIMARY KEY CLUSTERED (id)
);
CREATE UNIQUE NONCLUSTERED INDEX UX_excel_column_mappings_key ON dbo.excel_column_mappings (system_field_key);
GO

-- 銷售訂單主檔（Header，防費用翻倍）
CREATE TABLE dbo.sales_orders (
    id                      BIGINT IDENTITY(1,1) NOT NULL,
    platform_order_no       NVARCHAR(100)        NOT NULL, -- 蝦皮訂單編號（冪等唯一鍵）
    status                  NVARCHAR(30)         NOT NULL, -- TO_SHIP, SHIPPING, COMPLETED, CANCELLED
    order_created_at        DATETIME2(3)         NULL,
    completed_at            DATETIME2(3)         NULL,     -- 營收與毛利認列基準日
    product_total_amount    DECIMAL(18, 2)       NOT NULL CONSTRAINT DF_so_product_total DEFAULT (0.00),
    buyer_shipping_fee      DECIMAL(18, 2)       NOT NULL CONSTRAINT DF_so_buyer_ship DEFAULT (0.00), -- 代收轉付運費，不計入毛利
    seller_voucher          DECIMAL(18, 2)       NOT NULL CONSTRAINT DF_so_seller_voucher DEFAULT (0.00),
    seller_coin_cashback    DECIMAL(18, 2)       NOT NULL CONSTRAINT DF_so_seller_coin DEFAULT (0.00), -- 賣家負擔蝦幣回饋券
    transaction_fee         DECIMAL(18, 2)       NOT NULL CONSTRAINT DF_so_tx_fee DEFAULT (0.00),
    service_fee             DECIMAL(18, 2)       NOT NULL CONSTRAINT DF_so_service_fee DEFAULT (0.00),
    payment_processing_fee  DECIMAL(18, 2)       NOT NULL CONSTRAINT DF_so_pay_fee DEFAULT (0.00),
    return_shipping_fee     DECIMAL(18, 2)       NOT NULL CONSTRAINT DF_so_ret_ship_fee DEFAULT (0.00),
    total_cogs              DECIMAL(18, 2)       NULL,     -- 僅於 COMPLETED 當下鎖定認列
    gross_profit            DECIMAL(18, 2)       NULL,     -- 僅於 COMPLETED 當下鎖定計算
    created_at              DATETIME2(3)         NOT NULL CONSTRAINT DF_sales_orders_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at              DATETIME2(3)         NOT NULL CONSTRAINT DF_sales_orders_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_sales_orders PRIMARY KEY CLUSTERED (id),
    CONSTRAINT CK_sales_orders_status CHECK (status IN (N'TO_SHIP', N'SHIPPING', N'COMPLETED', N'CANCELLED'))
);
CREATE UNIQUE NONCLUSTERED INDEX UX_sales_orders_platform_order_no ON dbo.sales_orders (platform_order_no);
CREATE NONCLUSTERED INDEX IX_sales_orders_status_completed ON dbo.sales_orders (status, completed_at DESC);
GO

-- 銷售訂單明細（Items）
CREATE TABLE dbo.sales_order_items (
    id                      BIGINT IDENTITY(1,1) NOT NULL,
    sales_order_id          BIGINT               NOT NULL,
    sku_id                  BIGINT               NOT NULL,
    shopee_item_model_code  NVARCHAR(128)        NOT NULL,
    shopee_item_name        NVARCHAR(500)        NULL,
    quantity                INT                  NOT NULL,
    returned_quantity       INT                  NOT NULL CONSTRAINT DF_so_items_ret_qty DEFAULT (0),
    unit_price              DECIMAL(18, 2)       NOT NULL,
    unit_cost_snapshot      DECIMAL(18, 4)       NULL, -- 僅於 COMPLETED 扣減 on_hand 時寫入當下 avg_unit_cost
    CONSTRAINT PK_sales_order_items PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_so_items_so_id FOREIGN KEY (sales_order_id) REFERENCES dbo.sales_orders (id) ON DELETE NO ACTION,
    CONSTRAINT FK_so_items_sku_id FOREIGN KEY (sku_id) REFERENCES dbo.skus (id) ON DELETE NO ACTION,
    CONSTRAINT CK_so_items_qty_positive CHECK (quantity > 0),
    CONSTRAINT CK_so_items_ret_qty_valid CHECK (returned_quantity >= 0 AND returned_quantity <= quantity),
    CONSTRAINT CK_so_items_unit_price_non_neg CHECK (unit_price >= 0)
);
CREATE UNIQUE NONCLUSTERED INDEX UX_so_items_so_shopee_code ON dbo.sales_order_items (sales_order_id, shopee_item_model_code);
CREATE NONCLUSTERED INDEX IX_so_items_so_id ON dbo.sales_order_items (sales_order_id);
CREATE NONCLUSTERED INDEX IX_so_items_sku_id ON dbo.sales_order_items (sku_id);
GO

-- 銷貨退回單（由蝦皮匯入自動生成，初始 PENDING_INSPECTION，人工驗收結案後 COMPLETED）
CREATE TABLE dbo.sales_returns (
    id                  BIGINT IDENTITY(1,1) NOT NULL,
    return_no           NVARCHAR(64)         NOT NULL,
    sales_order_id      BIGINT               NOT NULL,
    status              NVARCHAR(30)         NOT NULL, -- PENDING_INSPECTION, COMPLETED
    inspected_at        DATETIME2(3)         NULL,
    inspected_by        BIGINT               NULL,
    note                NVARCHAR(500)        NULL,
    created_at          DATETIME2(3)         NOT NULL CONSTRAINT DF_sales_returns_created_at DEFAULT (SYSUTCDATETIME()),
    updated_at          DATETIME2(3)         NOT NULL CONSTRAINT DF_sales_returns_updated_at DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT PK_sales_returns PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_sales_returns_so_id FOREIGN KEY (sales_order_id) REFERENCES dbo.sales_orders (id) ON DELETE NO ACTION,
    CONSTRAINT FK_sales_returns_inspected_by FOREIGN KEY (inspected_by) REFERENCES dbo.users (id) ON DELETE NO ACTION,
    CONSTRAINT CK_sales_returns_status CHECK (status IN (N'PENDING_INSPECTION', N'COMPLETED'))
);
CREATE UNIQUE NONCLUSTERED INDEX UX_sales_returns_no ON dbo.sales_returns (return_no);
CREATE NONCLUSTERED INDEX IX_sales_returns_status_created ON dbo.sales_returns (status, created_at DESC);
CREATE NONCLUSTERED INDEX IX_sales_returns_so_id ON dbo.sales_returns (sales_order_id);
GO

CREATE TABLE dbo.sales_return_items (
    id                      BIGINT IDENTITY(1,1) NOT NULL,
    sales_return_id         BIGINT               NOT NULL,
    sales_order_item_id     BIGINT               NOT NULL,
    sku_id                  BIGINT               NOT NULL,
    return_qty              INT                  NOT NULL,
    good_qty                INT                  NOT NULL CONSTRAINT DF_sr_items_good_qty DEFAULT (0),
    defective_qty           INT                  NOT NULL CONSTRAINT DF_sr_items_defective_qty DEFAULT (0),
    defective_disposition   NVARCHAR(40)         NULL,     -- SCRAP, PENDING_SUPPLIER_RETURN（當 defective_qty > 0 必填）
    original_unit_cost      DECIMAL(18, 4)       NOT NULL, -- 原銷售單明細認列之 unit_cost_snapshot
    CONSTRAINT PK_sales_return_items PRIMARY KEY CLUSTERED (id),
    CONSTRAINT FK_sr_items_sr_id FOREIGN KEY (sales_return_id) REFERENCES dbo.sales_returns (id) ON DELETE NO ACTION,
    CONSTRAINT FK_sr_items_so_item_id FOREIGN KEY (sales_order_item_id) REFERENCES dbo.sales_order_items (id) ON DELETE NO ACTION,
    CONSTRAINT FK_sr_items_sku_id FOREIGN KEY (sku_id) REFERENCES dbo.skus (id) ON DELETE NO ACTION,
    CONSTRAINT CK_sr_items_qty_positive CHECK (return_qty > 0),
    CONSTRAINT CK_sr_items_good_non_neg CHECK (good_qty >= 0),
    CONSTRAINT CK_sr_items_defective_non_neg CHECK (defective_qty >= 0),
    CONSTRAINT CK_sr_items_qty_sum CHECK (good_qty + defective_qty <= return_qty),
    CONSTRAINT CK_sr_items_orig_cost_non_neg CHECK (original_unit_cost >= 0),
    CONSTRAINT CK_sr_items_disposition CHECK (
        defective_disposition IS NULL OR defective_disposition IN (N'SCRAP', N'PENDING_SUPPLIER_RETURN')
    ),
    CONSTRAINT CK_sr_items_defective_disp_consistency CHECK (
        (defective_qty = 0 AND defective_disposition IS NULL)
        OR (defective_qty > 0 AND defective_disposition IS NOT NULL)
    )
);
CREATE NONCLUSTERED INDEX IX_sr_items_sr_id ON dbo.sales_return_items (sales_return_id);
GO
