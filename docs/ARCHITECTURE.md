# 服飾零售業進銷存 ERP 系統架構設計文件（ARCHITECTURE.md）

* **文件版本**：v1.0（最終定案版）

* **依據規格**：`SPEC.md`（v1.0 最終定案版）

* **架構定位**：高內聚、單人可維運、強一致性之單體式（Monolith）內部營運系統。

* **架構紅線**：全系統嚴禁引入微服務、Redis、Kafka/RabbitMQ 或任何非必要中間件；嚴禁實作 `SPEC.md` 第 6 節排除項目。

## 1. 系統整體架構與部署拓撲

### 1.1 系統架構圖

本系統採用前後端分離、單體式後端與單一關聯式資料庫之極簡三層拓撲，並全數部署於 **Windows 原生環境**。前端 Nuxt（Vuetify + ECharts）以純靜態 SPA 編譯輸出，由反向代理（Nginx for Windows 或 IIS）直接託管靜態資源，並將 `/api/**` 請求轉發至本機 Spring Boot Monolith。

```mermaid
graph TB
    subgraph Client["使用者端（內部營運瀏覽器）"]
        Browser["Chrome / Edge 瀏覽器<br/>Nuxt SPA (ssr: false / Vuetify + ECharts)"]
    end

    subgraph SingleHost["單機 Windows 原生部署主機（Windows Server / Windows 10/11）"]
        Proxy["Nginx for Windows (NSSM Service) 或 IIS<br/>(HTTPS / TLS 終止 + 靜態檔託管)"]
        
        subgraph Backend["Spring Boot Monolith (NSSM Windows Service / JDK 21+)"]
            Security["Spring Security<br/>(Stateless JWT Filter)"]
            Controllers["REST Controllers<br/>(API 契約層)"]
            Services["Application & Domain Services<br/>(@Transactional / 悲觀鎖 / 成本計算器 / POI 解析)"]
            MyBatis["MyBatis (純 Mapper + 原生 T-SQL)<br/>(Flyway Schema Migration)"]
        end

        subgraph Database["Microsoft SQL Server (Windows 原生服務)"]
            MSSQL[("MS SQL Server (Express / Standard)<br/>(ACID / WITH UPDLOCK, ROWLOCK)<br/>僅監聽 127.0.0.1:1433")]
        end

        subgraph BackupJob["排程備份與異地同步（Windows Task Scheduler）"]
            TaskSched["Windows 工作排程器 (每日 03:00)<br/>daily_backup.ps1 (sqlcmd + 7-Zip/Compress-Archive)"]
            Rclone["rclone.exe<br/>加密同步至異地物件儲存"]
        end
    end

    subgraph Offsite["異地儲存空間"]
        CloudStorage[("Cloudflare R2 / AWS S3 /<br/>異地 NAS")]
    end

    Browser -->|"HTTPS (靜態資源 & REST JSON)"| Proxy
    Proxy -->|"/api/** -> 127.0.0.1:8080"| Security
    Security --> Controllers
    Controllers --> Services
    Services --> MyBatis
    MyBatis -->|"JDBC (127.0.0.1:1433 / 原生 T-SQL 悲觀鎖)"| MSSQL
    TaskSched -->|"T-SQL Full Backup (.bak) + Verify"| MSSQL
    TaskSched -->|"壓縮後觸發同步"| Rclone
    Rclone -->|"HTTPS 加密上傳"| CloudStorage
```

### 1.2 單人低成本部署方案

考量業務規模（約 3,000 活躍 SKU、日均約 10 筆訂單）與單人長期穩定維運目標，本系統採 **單機 Windows 原生環境部署**（明確**棄用 Docker Compose 與 WSL2**，以徹底避免 Windows 重啟後容器無法可靠自啟、以及 WSL2 記憶體回收異常之維運風險）：

1. **資料庫（Microsoft SQL Server 原生安裝）**：

   * 直接於 Windows 原生安裝 Microsoft SQL Server（**Express 與 Standard 版本皆完全相容**），以原生 Windows Service 運作並設定為開機自動啟動。

   * 資料庫檔案與本地備份目錄配置於本機磁碟（例如 `C:\ApparelERP\backups\`）。

2. **後端服務（Spring Boot + NSSM）**：

   * 將 Spring Boot 編譯為單一可執行 Fat JAR（例如 `C:\ApparelERP\backend\apparel-erp.jar`）。

   * 透過 **NSSM（Non-Sucking Service Manager）** 註冊為標準 Windows Service，配置開機自動啟動、標準輸出/錯誤日誌輪轉，以及異常退出自動重啟機制。

   * JVM 啟動參數強制鎖定系統時區為 UTC（**`-Duser.timezone=UTC`**），徹底杜絕 JDBC 讀寫 SQL Server `DATETIME2(3)` 時產生 8 小時時區飄移地雷，並透過 `127.0.0.1:8080` 提供內部 API 服務。

3. **前端託管與反向代理（Nginx for Windows 或 IIS）**：

   * 採用 **Nginx for Windows**（同樣透過 NSSM 託管為 Windows Service）或 Windows 內建 **IIS**。

   * 直接託管 Nuxt `nuxt generate` 產出之 `.output/public` 靜態資源，處理 HTTPS/TLS 終止，並將 `/api/**` 請求反向代理至 `http://127.0.0.1:8080`。

   * 需放寬反向代理請求大小限制（例如 Nginx 設定 `client_max_body_size 20M` 或調整 IIS `maxAllowedContentLength`），以容納蝦皮大型 Excel 匯入檔。

4. **網路隔離與防火牆策略**：

   * Windows 防火牆僅對外開放 HTTPS 埠（`443`，視需求開放 `80` 強制導向 HTTPS）。

   * 後端服務埠（`8080`）與 SQL Server 埠（`1433`）**嚴禁對外部網路開放**，強制僅限本機回環位址 `127.0.0.1` 存取。

### 1.3 SQL Server 每日自動備份與異地同步方案（符合 `SPEC.md 5.5`）

透過 **Windows 工作排程器（Task Scheduler）** 設定每日凌晨 `03:00`（離峰時段）以具備備份權限之本機帳號執行 PowerShell 自動化腳本 `C:\ApparelERP\scripts\daily_backup.ps1`（腳本開頭強制宣告 `$ErrorActionPreference = "Stop"`）：

1. **步驟一：執行 SQL Server 完整備份（Full Backup）**
   透過 `sqlcmd` 執行完整備份與校驗（`CHECKSUM`）。為確保 **100% 相容 SQL Server Express**（Express 版本不支援 T-SQL `COMPRESSION` 參數），備份指令**嚴禁**加入 `COMPRESSION`：

   ```sql
   BACKUP DATABASE [ApparelERP]
   TO DISK = N'C:\ApparelERP\backups\ApparelERP_YYYYMMDD_HHMMSS.bak'
   WITH FORMAT, INIT, CHECKSUM, STATS = 10;
   ```

2. **步驟二：驗證備份檔完整性**
   立即於壓縮前透過 `sqlcmd` 執行校驗，確保 `.bak` 檔案完整可還原：

   ```sql
   RESTORE VERIFYONLY
   FROM DISK = N'C:\ApparelERP\backups\ApparelERP_YYYYMMDD_HHMMSS.bak'
   WITH CHECKSUM;
   ```

3. **步驟三：外部壓縮與異地加密同步（Off-site Sync）**

   * 驗證通過後，透過 PowerShell（`Compress-Archive`）或 7-Zip（`7z.exe`）將 `.bak` 檔壓縮（例如產出 `ApparelERP_YYYYMMDD_HHMMSS.7z` 或 `.zip`），壓縮完成後移除未壓縮之原始 `.bak` 檔以節省磁碟空間。

   * 使用 `rclone.exe copy`（搭配 `rclone crypt` 端對端加密）將當日壓縮備份檔上傳至異地儲存空間（例如 Cloudflare R2 / AWS S3 / Backblaze B2）。

   * **保留策略（Retention Policy）**：

     * 本地磁碟（`C:\ApparelERP\backups\`）由腳本自動清理超過 **7 天**之舊備份檔（避免撐爆單機磁碟）。

     * 異地物件儲存設定 Lifecycle Rule：每日備份保留 **30 天**，每月 1 號之備份保留 **12 個月**。

4. **步驟四：失敗告警**

   * 腳本全程包覆於 `try { ... } catch { ... }` 區塊，搭配開頭之 `$ErrorActionPreference = "Stop"` 並檢查每次外部指令（`sqlcmd`、`7z.exe`、`rclone.exe`）之 `$LASTEXITCODE -ne 0`；若任一步驟發生異常，立即於 `catch` 區塊透過 Webhook（Telegram Bot / Discord Webhook / Email）發送備份失敗告警通知維運者。

### 1.4 認證與授權設計

本系統定位為單人/極小團隊內部營運後台，採取**極簡安全原則**，不設計複雜的 RBAC（角色/權限樹）：

* **驗證機制**：Stateless JWT（HS256 或 RS256 簽章），由 Spring Security 攔截器統一驗證 `Authorization: Bearer <token>`。**JWT Secret 強制由作業系統環境變數注入**（嚴禁寫死於原始碼或版本庫中）。

* **密碼儲存**：使用 `BCryptPasswordEncoder`（strength = 12）雜湊儲存於 `users` 表。

* **初始管理員安全建置**：系統啟動時透過 `ApplicationRunner` 檢查 `dbo.users` 表，**僅當資料表為空時**，讀取環境變數（`ERP_INIT_ADMIN_USERNAME` / `ERP_INIT_ADMIN_PASSWORD`）以 BCrypt 雜湊後寫入初始帳號（若資料表為空且未提供環境變數則中止啟動並報錯）。**嚴禁將正式密碼明文或預設密碼寫進 Flyway SQL Migration 腳本**。

* **Token 策略**：

  * Access Token 效期設為 **12 小時**（涵蓋單日完整作業時段，避免作業中頻繁登出）。

  * 不實作分散式黑名單（嚴禁引入 Redis）；若需強制失效，透過重啟服務更換 Secret 或更新 `users.is_active = 0`（JWT Filter 驗證簽章後可輕量查詢使用者啟用狀態，日均低流量下對 DB 零負擔）。

* **權限模型**：僅區分單一系統管理員/操作員角色（`ROLE_OPERATOR`），登入成功即可操作所有內部 API；登入接口 `/api/v1/auth/login` 需實作簡易記憶體級別防暴力破解（同 IP 連續失敗鎖定 5 分鐘）。

## 2. 核心資料庫設計（SQL Server DDL Schema & ER Model）

### 2.1 核心 ER Diagram

```mermaid
erDiagram
    spus ||--o{ skus : "1:N"
    skus ||--|| sku_inventories : "1:1 (高內聚鎖定)"
    skus ||--o{ supplier_sku_mappings : "1:N"
    suppliers ||--o{ supplier_sku_mappings : "1:N"
    skus ||--o{ shopee_sku_mappings : "1:N"
    skus ||--o{ inventory_ledger : "1:N (Append-Only)"

    inventory_adjustments ||--o{ inventory_adjustment_items : "1:N"
    skus ||--o{ inventory_adjustment_items : "1:N"

    suppliers ||--o{ purchase_orders : "1:N"
    purchase_orders ||--o{ purchase_order_items : "1:N"
    skus ||--o{ purchase_order_items : "1:N"
    purchase_orders ||--o{ purchase_payments : "1:N"

    suppliers ||--o{ purchase_returns : "1:N"
    purchase_returns ||--o{ purchase_return_items : "1:N"
    skus ||--o{ purchase_return_items : "1:N"

    suppliers ||--o{ supplier_credit_ledger : "1:N (Append-Only)"

    sales_orders ||--o{ sales_order_items : "1:N"
    skus ||--o{ sales_order_items : "1:N"
    sales_orders ||--o{ sales_returns : "1:N"
    sales_returns ||--o{ sales_return_items : "1:N"
    sales_order_items ||--o{ sales_return_items : "1:N"
    skus ||--o{ sales_return_items : "1:N"
```

### 2.2 資料庫全域規範

1. **字元編碼**：所有文字欄位（含品名、規格、備註、蝦皮含 Emoji 商品名稱如 `🔥`）一律使用 `NVARCHAR`，資料庫定序建議採 `SQL_Latin1_General_CP1_CI_AS` 或 `Chinese_Taiwan_Stroke_CI_AS`（`NVARCHAR` 原生支援 UTF-16 Unicode）。**嚴禁使用 `VARCHAR`**。

2. **時間型別與時區**：一律使用 `DATETIME2(3)`。資料庫內部統一儲存 **UTC 時間**（預設 `SYSUTCDATETIME()`）；所有 API 請求/回應統一使用 **ISO-8601 含時區偏移格式**（如 `2026-12-16T15:30:00+08:00`），蝦皮 Excel 報表之台灣時間於 Parser 層明確以 `Asia/Taipei` 解析後轉為 UTC 寫入。

3. **數值精度**：

   * 所有金額欄位（單價、總金額、平台費用、帳本分錄、價差、營業費用）：`DECIMAL(18, 2)`。

   * 所有單位成本欄位（`avg_unit_cost`、單據單位成本快照、流水單位成本）：`DECIMAL(18, 4)`。

   * 所有數量欄位：`INT`。

4. **底層防呆約束**：

   * `sku_inventories` 強制附加 `CHECK (on_hand >= 0)` 與 `CHECK (reserved >= 0)`。

   * 全資料庫所有 Foreign Key 明確宣告 `ON DELETE NO ACTION`，**嚴禁 `CASCADE`**。

   * 主檔停用一律採 `is_active BIT NOT NULL DEFAULT 1`。

5. **高內聚鎖定優化**：

   * 將高頻更新之 `on_hand`、`reserved`、`avg_unit_cost` 拆分為獨立表 `sku_inventories`（與 `skus` 為 1:1 關聯，主鍵即為 `sku_id`），避免執行 `WITH (UPDLOCK, ROWLOCK)` 時阻塞商品主檔查詢。

### 2.3 完整 SQL Server DDL（`V1__init_schema.sql`）

以下 T-SQL 可直接作為 Flyway 初始化腳本於 Microsoft SQL Server 執行：

```sql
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
```

### 2.4 關鍵索引與約束總結

| 資料表 | 索引名稱 | 型態 | 欄位組合 | 工程目的 |
| :--- | :--- | :--- | :--- | :--- |
| `skus` | `UX_skus_internal_sku_code` | `UNIQUE` | `(internal_sku_code)` | 內部貨號全域唯一鍵 |
| `shopee_sku_mappings` | `UX_shopee_sku_mappings_code` | `UNIQUE` | `(shopee_item_model_code)` | 確保蝦皮 `商品ID_規格ID` 唯一映射 |
| `supplier_sku_mappings` | `IX_supplier_sku_mappings_code_lookup` | `NONCLUSTERED` | `(supplier_sku_code) INCLUDE (...)` | 加速進貨單與商品頁「廠商貨號反查」 |
| `sales_orders` | `UX_sales_orders_platform_order_no` | `UNIQUE` | `(platform_order_no)` | 蝦皮訂單冪等性 Upsert 核心防呆 |
| `sales_order_items` | `UX_so_items_so_shopee_code` | `UNIQUE` | `(sales_order_id, shopee_item_model_code)` | 確保同單聚合後之商品編碼唯一性，支援冪等比對 |
| `purchase_order_items` / `purchase_return_items` / `inventory_adjustment_items` | `UX_*_sku` | `UNIQUE` | `(單據主檔外鍵, sku_id)` | 單張單據禁止重複列出同一 SKU |
| `inventory_ledger` | `IX_inventory_ledger_sku_created` | `NONCLUSTERED` | `(sku_id, created_at DESC)` | 加速單一 SKU 庫存異動歷史查詢 |
| `supplier_credit_ledger` | `IX_scl_supplier_id_id` | `NONCLUSTERED` | `(supplier_id, id DESC) INCLUDE (...)` | 鎖定廠商後 $O(1)$ 讀取最新一筆 `balance_after` |

## 3. 後端架構設計（Spring Boot + 純 MyBatis）

### 3.1 套件結構（Package-by-Feature）

採用高內聚的 **Package-by-Feature** 模組劃分，資料存取層全面採用 **純 MyBatis**，每個業務模組內區分為 `controller`、`service`、`domain`、`mapper`、`dto`，並將動態 SQL 與複雜查詢置於 `src/main/resources/mapper/`：

```text
com.apparel.erp
├── common
│   ├── config          # SecurityConfig, JacksonConfig (ISO-8601), MyBatisConfig, UtcInstantTypeHandler
│   ├── exception       # GlobalExceptionHandler, BusinessException, BatchImportValidationException
│   ├── response        # ApiResponse<T>, ErrorResponse, PageResponse<T>
│   └── security        # JwtTokenProvider, JwtAuthenticationFilter
├── auth                # 登入與使用者管理（含初始管理員 ApplicationRunner）
├── catalog             # SPU, SKU, Supplier, SupplierSkuMapping, ShopeeSkuMapping
├── inventory           # SkuInventory, InventoryLedger, InventoryAdjustment, InventoryCostCalculator
├── purchasing          # PurchaseOrder, PurchasePayment, PurchaseReturn, SupplierCreditLedger
├── finance             # OperatingExpense, CostVariance
├── sales               # ExcelColumnMapping, ShopeeExcelParser, ShopeeImportService, SalesOrder, SalesReturn
└── dashboard           # 首頁營運警示 KPI 與近 30 日趨勢統計

src/main/resources/
├── db/migration/       # Flyway SQL Server Migration 腳本 (V1__init_schema.sql ...)
└── mapper/             # MyBatis XML Mapper（動態條件查詢、批次 <foreach> 鎖定、分頁與彙總統計）
```

**各層職責規範**：

* **Controller 層**：僅負責 DTO 驗證（`@Valid`）、分頁參數綁定、呼叫 Service 與回傳 `ApiResponse`，嚴禁包含商業邏輯或交易標註。

* **Service 層**：控制 `@Transactional` 交易邊界、嚴格遵守三層悲觀鎖順序、呼叫領域計算器與跨模組服務。

* **Domain 層**：封裝純粹的 POJO 實體模型（Entity）與無狀態領域服務（如 `InventoryCostCalculator`）。

* **Mapper 層**：純 MyBatis `@Mapper` 介面與對應 XML，明確掌控每一條原生 T-SQL（含 `WITH (UPDLOCK, ROWLOCK)`、`OFFSET / FETCH` 分頁與儀表板彙總 SQL），無隱藏 ORM 行為。

### 3.2 DB Migration、MyBatis 持久化與時區防飄移規範

* **DB Migration**：導入 **Flyway**（`flyway-core` + `flyway-sqlserver`），所有 Schema 變更嚴格透過 `src/main/resources/db/migration/V{n}__{desc}.sql` 腳本控管。

* **純 MyBatis 選型紅線**：

  * 採用官方 `mybatis-spring-boot-starter`，**明確禁用 MyBatis-Plus 與 `PageHelper`**（避免黑箱攔截器改寫 SQL 導致 SQL Server 鎖提示失效或分頁錯亂）。

  * `application.yml` 強制設定：

    ```yaml
    spring:
      flyway:
        enabled: true
        baseline-on-migrate: false

    mybatis:
      mapper-locations: classpath:mapper/**/*.xml
      type-handlers-package: com.apparel.erp.common.config
      configuration:
        map-underscore-to-camel-case: true
        default-fetch-size: 100
        default-statement-timeout: 30
    ```

* **UTC 時區防飄移鐵律（杜絕 SQL Server `DATETIME2(3)` 8 小時偏差）**：

  1. **啟動期強制鎖定 UTC**：除部署端 `-Duser.timezone=UTC` 外，應用程式 `main()` 入口第一行必須明確執行 `TimeZone.setDefault(TimeZone.getTimeZone("UTC"))`，避免開發機或測試機因作業系統預設時區為 `Asia/Taipei` 導致行為不一致。
  2. **自訂 `UtcInstantTypeHandler`**：於 `common/config` 註冊實作 `BaseTypeHandler<Instant>` 之 `UtcInstantTypeHandler`，於 `PreparedStatement.setTimestamp(..., Calendar.getInstance(TimeZone.getTimeZone("UTC")))` 與 `ResultSet.getTimestamp(..., Calendar.getInstance(TimeZone.getTimeZone("UTC")))` 強制傳入 UTC `Calendar`，確保 Java `Instant` 與 SQL Server `DATETIME2(3)` / `SYSUTCDATETIME()` 之間永遠零時差。
  3. **台灣歸屬日期查詢區間換算**：所有依「台灣歸屬日期」篩選的查詢（如銷售訂單完成日、儀表板本月與近 30 日統計），**嚴禁**在 SQL `WHERE` 條件中對 `DATETIME2` 欄位包覆函數（例如 `AT TIME ZONE` 或 `DATEADD`），必須統一於 Java Service 層透過 `ZoneId.of("Asia/Taipei")` 換算為 **UTC 半開區間 `[startUtc, endUtc)`** 傳入 SQL（`WHERE completed_at >= #{startUtc} AND completed_at < #{endUtc}`），確保查詢 100% 命中時間索引。

* **真實資料庫整合測試鐵律**：因純 MyBatis 不具備啟動期 Schema 自動校驗機制，**規定所有涉及寫入（`INSERT` / `UPDATE`）與悲觀鎖定（`WITH (UPDLOCK, ROWLOCK)`）之 Mapper 方法，必須撰寫 Spring Boot 整合測試並直接針對真實 Microsoft SQL Server 執行驗證**，確保 SQL 語法、欄位名稱與 `map-underscore-to-camel-case` 映射 100% 正確無誤。

### 3.3 核心工程規範與契約設計

#### 3.3.1 悲觀鎖與三層全域防死鎖契約（純 MyBatis + 原生 T-SQL）

為徹底消除併發交易造成的重複作廢、重複驗收、超付、庫存穿底與死鎖（Deadlock），全系統強制執行**三層全域加鎖順序鐵律**：

> **全域防死鎖加鎖順序**：
>
> 1. **第一層：`suppliers`**（凡涉及儲值金帳本或需序列化該廠商帳務操作時優先上鎖）
>
> 2. **第二層：單據主檔（`purchase_orders` / `purchase_payments` / `sales_returns`）**（凡涉及單據狀態檢查與推進之操作，檢查狀態前必先鎖定目標單據列；若同交易同時鎖定 `purchase_orders` 與 `purchase_payments`，一律先鎖 `purchase_orders` 再鎖 `purchase_payments`）
>
> 3. **第三層：`sku_inventories`（依 `sku_id ASC` 升冪排序）**（最後鎖定所有異動之 SKU 庫存列）

**1. 廠商儲值金帳本前置鎖（`SupplierMapper` 契約）**：

```java
@Mapper
public interface SupplierMapper {

    /**
     * 異動 supplier_credit_ledger 前必須先鎖定 suppliers 主檔列，嚴禁鎖定流水表本身。
     */
    @Select("SELECT * FROM dbo.suppliers WITH (UPDLOCK, ROWLOCK) WHERE id = #{supplierId}")
    Optional<Supplier> selectByIdForUpdate(@Param("supplierId") Long supplierId);
}
```

**2. 單據主檔悲觀鎖（防止重複作廢、重複驗收、超付）**：

```java
@Mapper
public interface PurchaseOrderMapper {

    @Select("SELECT * FROM dbo.purchase_orders WITH (UPDLOCK, ROWLOCK) WHERE id = #{id}")
    Optional<PurchaseOrder> selectByIdForUpdate(@Param("id") Long id);
}

@Mapper
public interface PurchasePaymentMapper {

    @Select("SELECT * FROM dbo.purchase_payments WITH (UPDLOCK, ROWLOCK) WHERE id = #{id}")
    Optional<PurchasePayment> selectByIdForUpdate(@Param("id") Long id);
}

@Mapper
public interface SalesReturnMapper {

    @Select("SELECT * FROM dbo.sales_returns WITH (UPDLOCK, ROWLOCK) WHERE id = #{id}")
    Optional<SalesReturn> selectByIdForUpdate(@Param("id") Long id);
}
```

**3. 庫存批次悲觀鎖（`SkuInventoryMapper` 介面與 XML 契約）**：

```java
@Mapper
public interface SkuInventoryMapper {

    /**
     * 依 sku_id 升冪排序並套用 SQL Server 悲觀寫鎖。
     * 呼叫端傳入前須去重且不可為空集合。
     */
    List<SkuInventory> selectBySkuIdsOrderBySkuIdAscForUpdate(@Param("skuIds") List<Long> skuIds);
}
```

```xml
<!-- src/main/resources/mapper/inventory/SkuInventoryMapper.xml -->
<select id="selectBySkuIdsOrderBySkuIdAscForUpdate" resultType="com.apparel.erp.inventory.domain.SkuInventory">
    SELECT *
    FROM dbo.sku_inventories WITH (UPDLOCK, ROWLOCK)
    WHERE sku_id IN
    <foreach collection="skuIds" item="skuId" open="(" separator="," close=")">
        #{skuId}
    </foreach>
    ORDER BY sku_id ASC
</select>
```

#### 3.3.2 移動加權平均、毛利與精度封裝（`InventoryCostCalculator`）

設計為無狀態、純函數（Pure Function）領域服務，集中封裝 `BigDecimal` 計算與 `RoundingMode.HALF_UP`：

* **常數定義**：

  * `COST_SCALE = 4`（對應 `DECIMAL(18, 4)`）

  * `MONEY_SCALE = 2`（對應 `DECIMAL(18, 2)`）

  * `ROUNDING = RoundingMode.HALF_UP`

* **核心方法契約**：

  1. `BigDecimal calculateWeightedAverageOnInbound(int oldOnHand, BigDecimal oldAvgCost, int inboundQty, BigDecimal inboundUnitCost)`：

     * 檢核 `oldOnHand >= 0` 且 `inboundQty > 0` 且 `inboundUnitCost >= 0`。

     * 若 `oldOnHand == 0`：直接回傳 `inboundUnitCost.setScale(4, RoundingMode.HALF_UP)`（**歸零重置防呆**）。

     * 若 `oldOnHand > 0`：計算

       $$\text{newAvg} = \frac{(\text{oldOnHand} \times \text{oldAvgCost}) + (\text{inboundQty} \times \text{inboundUnitCost})}{\text{oldOnHand} + \text{inboundQty}}$$

       以 `divide(..., 4, RoundingMode.HALF_UP)` 回傳。

  2. `BigDecimal calculateTotalCost(int qty, BigDecimal unitCost)`：

     * 回傳 `unitCost.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP)`。

  3. `BigDecimal calculateVariance(BigDecimal actualAmount, BigDecimal deductedInventoryCost)`：

     * 回傳 `actualAmount.subtract(deductedInventoryCost).setScale(2, RoundingMode.HALF_UP)`。

  4. `BigDecimal calculateGrossProfit(SalesOrderFeeSnapshot fees, BigDecimal totalCogs)`：

     * 明定銷售訂單單筆毛利計算公式（**明確排除代收轉付之 `buyer_shipping_fee`**）：

       $$\text{gross\_profit} = \text{product\_total\_amount} - \text{seller\_voucher} - \text{seller\_coin\_cashback} - \text{transaction\_fee} - \text{service\_fee} - \text{payment\_processing\_fee} - \text{return\_shipping\_fee} - \text{total\_cogs}$$

     * 結果以 `setScale(2, RoundingMode.HALF_UP)` 回傳。

#### 3.3.3 蝦皮 Excel 匯入兩階段交易架構

採用 **Apache POI (`poi-ooxml`)** 讀取 `.xlsx` 檔案，將匯入流程嚴格切分為**兩階段（Two-Phase）**，確保 DB Transaction 鎖定時間極短且具備完整 All-or-Nothing 原子性：

* **Phase 1：記憶體解析與預檢（無 DB Transaction / 不佔用鎖）**

  1. 讀取 `excel_column_mappings`，驗證上傳檔案標頭是否涵蓋所有 `is_required = 1` 欄位；缺少則直接拋出 `BusinessException(MISSING_EXCEL_COLUMNS)`。

  2. 逐列解析 Excel，依 `platform_order_no` 執行 `Group By` 拆分並落實以下邊界規則：

     * **未知狀態攔截**：驗證每筆訂單狀態必須屬於系統明確定義之蝦皮狀態（`尚未付款`、`待出貨`、`運送中`、`已完成`、`不成立`）。若解析到任何未知狀態，蒐集所有異常訂單與原始狀態字串，**直接中斷 Phase 1** 並回傳結構化錯誤清單（`UNKNOWN_ORDER_STATUS`）。
     * **費用正規化**：每組取第一列作為 Header 費用與狀態資料（含 `seller_coin_cashback`），**所有平台費用與優惠折抵欄位（`seller_voucher`、`seller_coin_cashback`、`transaction_fee`、`service_fee`、`payment_processing_fee`、`return_shipping_fee`）解析時一律以非負數正規化（`abs()`）**，避免蝦皮報表偶發負號表達導致毛利公式加減反轉。
     * **忽略未付款**：直接過濾狀態為 `尚未付款` 之訂單群組（不納入後續檢核與寫入）。
     * **同單重複商品聚合**：若同訂單內出現多列相同 `shopee_item_model_code`（例如加價購、滿額贈或促銷拆列），須依 `shopee_item_model_code` 合併為單一明細：加總 `quantity` 與 `returned_quantity`，並將 `unit_price` 以加權平均計算（`SUM(unit_price * quantity) / SUM(quantity)`，`HALF_UP` 取 2 位小數），確保與資料庫唯一索引 `UX_so_items_so_shopee_code` 一致及冪等比對唯一性。

  3. 收集所有有效訂單明細之 `shopee_item_model_code`（`商品ID_規格ID`），批次查詢 `shopee_sku_mappings`（僅限 `is_active = 1`）。

  4. **未綁定阻斷防呆**：若發現任何未綁定之 `shopee_item_model_code`，**立即中斷 Phase 1**，回傳結構化錯誤（含所有未綁定編碼、蝦皮原始品名與規格名），不進入 Phase 2。

* **Phase 2：單一 `@Transactional(rollbackFor = Exception.class)` 原子執行**

  1. 收集本批次所有涉及的 `sku_id`，去重並升冪排序後，呼叫 `SkuInventoryMapper.selectBySkuIdsOrderBySkuIdAscForUpdate(sortedSkuIds)` 一次性取得所有相關 SKU 的悲觀寫鎖，並載入記憶體 `Map<Long, SkuInventory>`。

  2. 依 `platform_order_no` 批次查詢現有 `sales_orders` 與明細。

  3. 建立錯誤蒐集器 `List<ShortageError> shortages`（**不可遇到第一筆缺貨就中斷，須跑完本批所有訂單以彙整完整缺貨清單**）。

  4. 逐筆依狀態機執行冪等性 Upsert：

     * 針對需扣減 `on_hand` 的訂單（新單即 `COMPLETED` 或舊單推進至 `COMPLETED`），先於記憶體檢核該 SKU 當前剩餘 `on_hand >= qty`。

     * 若不足，記錄 `{platformOrderNo, internalSkuCode, requiredQty, currentOnHand, shortageQty}` 至 `shortages`。

     * 若足夠，更新記憶體內 `SkuInventory` 狀態、鎖定 `unit_cost_snapshot`、`total_cogs` 與 `gross_profit`、寫入 `inventory_ledger`（`created_by` 記錄當前執行匯入之操作員 ID）。
     * **銷退單生成前置條件**：**僅當訂單目標狀態為 `COMPLETED`**（含新單即完成、由 `TO_SHIP`/`SHIPPING` 推進至 `COMPLETED`、或 `COMPLETED` 重複匯入）且明細 `returned_quantity` 有正向增量（$\Delta \text{qty} > 0$）時，才依該差額自動生成 `PENDING_INSPECTION` 銷貨退回單；`CANCELLED`、`TO_SHIP`、`SHIPPING` 等非 `COMPLETED` 狀態**嚴禁生成銷退單**。

  5. **整批原子性結算**：

     * 若 `!shortages.isEmpty()`，拋出自訂 `BatchImportValidationException(shortages)`，觸發 Spring `@Transactional` **整批 Rollback**（包含已寫入之訂單、流水與銷退單全數回滾），並由全域例外處理器回傳完整異常訂單與缺貨 SKU 清單。

     * 若無任何異常，Commit Transaction 並回傳匯入摘要（新增筆數、更新筆數、略過筆數、自動生成銷退單筆數）。

#### 3.3.4 統一分頁查詢規範（SQL Server 原生分頁）

因系統明確禁用 `PageHelper`，所有列表分頁 API 統一遵循以下標準契約：

* **請求參數**：統一接收 `page`（1-based，預設 `1`，最小值 `1`）與 `size`（預設 `20`，上限 `100`）；Service 層計算 `offset = (page - 1) * size`。

* **Mapper SQL 規範**：同一組查詢條件以 `<sql id="...Where">` 片段共用，明確撰寫兩支 SQL：

  1. `countByCondition(...)`：執行 `SELECT COUNT(*) FROM ... WHERE ...`；若結果為 `0` 則直接回傳空分頁，省去資料查詢。

  2. `selectPageByCondition(...)`：必須具備確定性 `ORDER BY`（必要時以 `id DESC` 作為 Tie-breaker），並使用 SQL Server 原生分頁語法：

     ```sql
     ORDER BY created_at DESC, id DESC
     OFFSET #{offset} ROWS FETCH NEXT #{size} ROWS ONLY
     ```

* **統一回應結構（`PageResponse<T>`）**：

  ```json
  {
    "items": [ ... ],
    "page": 1,
    "size": 20,
    "totalElements": 145,
    "totalPages": 8
  }
  ```

#### 3.3.5 單據編號產生規則（SQL Server `SEQUENCE`）

所有系統自產單據編號皆透過 SQL Server 原生 `NEXT VALUE FOR dbo.seq_*` 無鎖取號，避免高併發下 `MAX() + 1` 鎖表或單號碰撞。

* **格式規範**：`{PREFIX}-{yyyyMMdd}-{6位零補齊流水號}`（例如 `PO-20261216-000001`），其中 `{yyyyMMdd}` 強制以台灣時區（`ZoneId.of("Asia/Taipei")`）之當日日期產生。
* **前綴與序列對應表**：

| 單據類型 | 前綴（`PREFIX`） | 對應 SQL Server Sequence |
| :--- | :--- | :--- |
| 進貨單 | `PO` | `dbo.seq_po_no` |
| 廠商付款單 | `PAY` | `dbo.seq_payment_no` |
| 廠商退貨單 | `PR` | `dbo.seq_purchase_return_no` |
| 庫存調整單 | `ADJ` | `dbo.seq_adjustment_no` |
| 營業費用單 | `EXP` | `dbo.seq_expense_no` |
| 銷貨退回單 | `SR` | `dbo.seq_sales_return_no` |

### 3.4 統一錯誤處理（`@RestControllerAdvice`）

所有 API 回應統一封裝，並特別為蝦皮整批匯入失敗設計結構化 Payload：

```json
// 成功回應格式
{
  "success": true,
  "data": { ... },
  "timestamp": "2026-12-16T15:30:00+08:00"
}

// 一般商業錯誤格式 (HTTP 400 / 409 / 422)
{
  "success": false,
  "error": {
    "code": "PURCHASE_VOID_INSUFFICIENT_STOCK",
    "message": "進貨單作廢失敗：部分 SKU 實際庫存不足，無法穿底扣減。",
    "details": [
      { "internalSkuCode": "TEE-BLK-M", "requiredQty": 10, "currentOnHand": 6 }
    ]
  },
  "timestamp": "2026-12-16T15:30:00+08:00"
}

// 蝦皮整批匯入失敗專屬 Payload (HTTP 422 Unprocessable Entity)
{
  "success": false,
  "error": {
    "code": "SHOPEE_IMPORT_VALIDATION_FAILED",
    "message": "整批匯入已全數回滾（未寫入任何資料），請修正以下異常後重新匯入。",
    "details": {
      "phase": "PHASE_1_UNBOUND_SKU", // 或 "PHASE_1_UNKNOWN_STATUS" / "PHASE_2_INSUFFICIENT_STOCK"
      "unknownOrderStatuses": [
        {
          "platformOrderNo": "261215XYZ99999",
          "rawStatus": "退貨/退款審核中"
        }
      ],
      "unboundMappings": [
        {
          "shopeeItemModelCode": "24819201_9928172",
          "shopeeItemName": "🔥韓系顯瘦針織上衣",
          "shopeeModelName": "燕麥色 / F"
        }
      ],
      "stockShortages": [
        {
          "platformOrderNo": "261215ABCDEF01",
          "internalSkuCode": "KNT-OAT-F",
          "requiredQty": 2,
          "currentOnHand": 1,
          "shortageQty": 1
        }
      ]
    }
  },
  "timestamp": "2026-12-16T15:30:00+08:00"
}
```

## 4. 核心狀態機與業務流程（State Machines & Flows）

### 4.1 進貨單過帳與作廢流程

```mermaid
flowchart TD
    subgraph PostTx["進貨單過帳 @Transactional"]
        P1["1. 取得明細所有 sku_id 升冪排序<br/>鎖定 sku_inventories (UPDLOCK, ROWLOCK)"]
        P2["2. 寫入 purchase_orders (POSTED)<br/>與 purchase_order_items"]
        P3["3. 呼叫 InventoryCostCalculator<br/>重算 avg_unit_cost (on_hand=0 則重置)"]
        P4["4. 更新 sku_inventories.on_hand += qty<br/>與新 avg_unit_cost"]
        P5["5. 寫入 inventory_ledger (PURCHASE_IN)"]
        P1 --> P2 --> P3 --> P4 --> P5
    end

    subgraph VoidTx["進貨單作廢 @Transactional（嚴格三層加鎖順序）"]
        V1["1. 查詢 PO 取得 supplier_id（不鎖）<br/>依序鎖定：<br/>① suppliers (UPDLOCK, ROWLOCK)<br/>② purchase_orders (UPDLOCK, ROWLOCK)"]
        V2["2. 鎖定後立即檢核 PO 狀態必須為 POSTED<br/>（杜絕併發重複作廢）"]
        V3{"前置檢核 1：<br/>是否無有效付款紀錄<br/>(PENDING / RECONCILED)<br/>且淨儲值金折抵 = 0 ?"}
        V4["3. 依明細 sku_id ASC 升冪鎖定<br/>③ sku_inventories (UPDLOCK, ROWLOCK)"]
        V5{"前置檢核 2：<br/>每項 SKU 是否滿足<br/>on_hand >= 進貨數量 ?"}
        V6["拋出錯誤阻擋作廢<br/>(提示先作廢付款/沖正儲值金<br/>或改走廠商退貨流程)"]
        V7["4. 扣減 sku_inventories.on_hand -= qty<br/>(嚴格維持 avg_unit_cost 不變)"]
        V8["5. 寫入 inventory_ledger (PURCHASE_VOID_OUT)"]
        V9["6. 計算作廢價差 =<br/>PO總金額 - SUM(qty * 現行 avg_unit_cost)<br/>若差額 != 0 寫入 cost_variances"]
        V10["7. 更新 purchase_orders.status = VOIDED"]

        V1 --> V2 --> V3
        V3 -- 否 --> V6
        V3 -- 是 --> V4 --> V5
        V5 -- 否 --> V6
        V5 -- 是 --> V7 --> V8 --> V9 --> V10
    end
```

* **金流防呆計算細節**：鎖定 `suppliers` 與 `purchase_orders` 後，查詢 `purchase_payments` 確認該 `po_id` 無 `status IN ('PENDING_CONFIRMATION', 'RECONCILED')` 之紀錄；同時查詢 `supplier_credit_ledger` 針對 `reference_type = 'PURCHASE_ORDER' AND reference_id = :poId` 加總所有 `PURCHASE_OFFSET` 與 `VOID_REVERSAL` 金額，必須等於 `0.00` 方可作廢。

### 4.2 廠商付款核銷與儲值金折抵流程

```mermaid
stateDiagram-v2
    direction LR
    [*] --> RECONCILED : 現金付款 (CASH)<br/>建立即核銷
    [*] --> PENDING_CONFIRMATION : 匯款付款 (BANK_TRANSFER)<br/>待廠商確認入帳
    PENDING_CONFIRMATION --> RECONCILED : 人工確認已入帳
    PENDING_CONFIRMATION --> VOIDED : 作廢付款紀錄
    RECONCILED --> VOIDED : 作廢付款紀錄<br/>(作廢進貨單前置動作)
```

**交易邊界與三層悲觀鎖定步驟**：

1. **建立付款紀錄（現金/匯款）**（`@Transactional`）：

   * **必先上鎖**：呼叫 `PurchaseOrderMapper.selectByIdForUpdate(poId)` 鎖定目標 `purchase_orders` 主檔列（`WITH (UPDLOCK, ROWLOCK)`），序列化同一進貨單之併發付款請求，杜絕超付。

   * **狀態與金額檢核**：確認 `purchase_orders.status == 'POSTED'`，且 `累計有效付款金額 + 淨儲值金折抵 + 本次付款金額 <= purchase_orders.total_amount`。

   * 寫入 `purchase_payments`：`CASH` 直接設 `status = 'RECONCILED'` 並寫入 `reconciled_at`；`BANK_TRANSFER` 設 `status = 'PENDING_CONFIRMATION'`。

2. **匯款確認入帳（核銷）與作廢付款紀錄**（`@Transactional`）：

   * **必先上鎖**：呼叫 `PurchasePaymentMapper.selectByIdForUpdate(paymentId)` 鎖定目標 `purchase_payments` 主檔列（`WITH (UPDLOCK, ROWLOCK)`），再檢查狀態（核銷前須為 `PENDING_CONFIRMATION`；作廢前須非 `VOIDED`），杜絕併發重複核銷或重複作廢。

3. **使用儲值金折抵進貨單（`PURCHASE_OFFSET`）**（`@Transactional`）：

   * **嚴格加鎖順序**：① 呼叫 `SupplierMapper.selectByIdForUpdate(supplierId)` 鎖定 `suppliers` 主檔列 → ② 呼叫 `PurchaseOrderMapper.selectByIdForUpdate(poId)` 鎖定 `purchase_orders` 主檔列。

   * 檢核 `purchase_orders.status == 'POSTED'`，查詢該廠商 `supplier_credit_ledger` 最新一筆分錄之 `balance_after`（無分錄則為 `0.00`）。

   * 檢核 `折抵金額 > 0`、`折抵金額 <= 當前可用儲值金餘額` 且 `折抵金額 <= 該進貨單剩餘未付應付餘額`。

   * 於 `supplier_credit_ledger` 新增一筆 `entry_type = 'PURCHASE_OFFSET'`、`amount = -折抵金額`、`balance_after = 舊餘額 - 折抵金額`、`reference_type = 'PURCHASE_ORDER'`、`reference_id = poId`。

4. **儲值金折抵沖正（`VOID_REVERSAL`）**（`@Transactional`）：

   * **嚴格加鎖順序**：① 呼叫 `SupplierMapper.selectByIdForUpdate(supplierId)` 鎖定 `suppliers` 主檔列 → ② 呼叫 `PurchaseOrderMapper.selectByIdForUpdate(poId)` 鎖定 `purchase_orders` 主檔列。

   * 驗證該進貨單尚有未沖正之折抵淨額 → 寫入正數 `VOID_REVERSAL` 分錄還原儲值金餘額。

### 4.3 蝦皮 Excel 匯入狀態機

```mermaid
stateDiagram-v2
    direction TB
    [*] --> Ignored : 尚未付款 (直接忽略不寫入)
    [*] --> TO_SHIP : 新單 待出貨<br/>[reserved += qty]
    [*] --> SHIPPING : 新單 運送中<br/>[reserved += qty]
    [*] --> COMPLETED : 新單 即已完成<br/>[檢核 on_hand>=qty; on_hand -= qty; 認列 COGS 與毛利]<br/>[若退貨數>0 -> 接續生成銷退單]
    [*] --> CANCELLED : 新單 不成立<br/>[僅寫入歷史紀錄; 嚴禁生成銷退單]

    TO_SHIP --> SHIPPING : 狀態推進<br/>[覆寫最新費用; 維持 reserved]
    TO_SHIP --> COMPLETED : 狀態推進<br/>[檢核 on_hand>=qty; reserved -= qty; on_hand -= qty]<br/>[覆寫最新費用; 認列營收、COGS 與毛利; 若退貨數>0 生成銷退單]
    TO_SHIP --> CANCELLED : 狀態推進<br/>[reserved -= qty; 覆寫最新費用; 嚴禁生成銷退單]

    SHIPPING --> COMPLETED : 狀態推進<br/>[檢核 on_hand>=qty; reserved -= qty; on_hand -= qty]<br/>[覆寫最新費用; 認列營收、COGS 與毛利; 若退貨數>0 生成銷退單]
    SHIPPING --> CANCELLED : 狀態推進<br/>[reserved -= qty; 覆寫最新費用; 嚴禁生成銷退單]

    COMPLETED --> COMPLETED : 重複匯入<br/>[僅當退貨數正向增加時生成差額銷退單]
```

**單筆毛利（`gross_profit`）認列公式（僅於 `COMPLETED` 當下鎖定計算，絕不回溯）**：

$$\text{gross\_profit} = \text{product\_total\_amount} - \text{seller\_voucher} - \text{seller\_coin\_cashback} - \text{transaction\_fee} - \text{service\_fee} - \text{payment\_processing\_fee} - \text{return\_shipping\_fee} - \text{total\_cogs}$$

> 註：
> 1. `buyer_shipping_fee` 屬平台代收轉付物流運費，明確排除於毛利公式之外。
> 2. 所有平台費用與優惠折抵欄位在 Phase 1 解析時已統一經 `abs()` 正規化為非負數。

**關鍵邊界規則防呆**：

* **未知狀態攔截**：Phase 1 若遇非 `尚未付款`/`待出貨`/`運送中`/`已完成`/`不成立` 之未知狀態，直接中斷並回傳 `UNKNOWN_ORDER_STATUS` 異常清單。
* **同單重複商品聚合**：同訂單內重複出現相同 `shopee_item_model_code` 時，於 Phase 1 依該編碼加總 `quantity` 與 `returned_quantity`（`unit_price` 採加權平均），再進入狀態機比對。
* **銷退單生成唯一條件**：僅當訂單目標狀態為 `COMPLETED` 且 `returned_quantity` 有正向增量（$\Delta > 0$）時，才生成 `PENDING_INSPECTION` 銷貨退回單；`CANCELLED` 等非 `COMPLETED` 狀態嚴禁生成銷退單。

**「首次匯入即已完成且含退貨」之嚴格執行順序（同一 `@Transactional` 內）**：

1. 依 `sku_id ASC` 鎖定 `sku_inventories`（已在 Phase 2 開頭批次完成）。

2. 寫入 `sales_orders`（`status = 'COMPLETED'`）與 `sales_order_items`（`returned_quantity` 記錄本次退貨數）。

3. 檢核 $\text{on\_hand} \ge \text{quantity}$，執行 `on_hand -= quantity`，將當下 `avg_unit_cost` 鎖定寫入 `sales_order_items.unit_cost_snapshot`，並計算認列 `sales_orders.total_cogs` 與 `gross_profit`，寫入 `inventory_ledger`（`SALES_SHIP_OUT`）。

4. 確認 `returned_quantity > 0` 後，**接續生成**一筆 `sales_returns`（`status = 'PENDING_INSPECTION'`）與 `sales_return_items`（`return_qty = returned_quantity`，`original_unit_cost = unit_cost_snapshot`）。**此步驟不異動任何庫存**。

### 4.4 銷貨退回單人工驗收結案流程

```mermaid
flowchart TD
    subgraph InspectTx["銷貨退回單人工驗收結案 @Transactional（嚴格加鎖順序）"]
        I1["1. 優先鎖定目標單據主檔列：<br/>② sales_returns (UPDLOCK, ROWLOCK)"]
        I2["2. 鎖定後立即檢核 status 必須為 PENDING_INSPECTION<br/>（杜絕併發重複驗收與重複加回庫存）"]
        I3["3. 檢核每項明細滿足：<br/>good_qty + defective_qty == return_qty<br/>且 defective_qty > 0 時必填 defective_disposition"]
        I4["4. 收集所有 good_qty > 0 之 sku_id 升冪排序<br/>③ 鎖定 sku_inventories (UPDLOCK, ROWLOCK)"]
        I5["5. 處理良品 (good_qty > 0)：<br/>以 original_unit_cost (原銷售單 COGS)<br/>呼叫 InventoryCostCalculator 重算 avg_unit_cost<br/>更新 sku_inventories.on_hand += good_qty"]
        I6["6. 寫入 inventory_ledger (SALES_RETURN_GOOD_IN)<br/>記錄 original_unit_cost 與前後平均成本"]
        I7["7. 處理瑕疵品 (defective_qty > 0)：<br/>不異動 sku_inventories.on_hand<br/>於 sales_return_items 留存 SCRAP 或 PENDING_SUPPLIER_RETURN"]
        I8["8. 更新 sales_returns.status = COMPLETED<br/>寫入 inspected_at 與 inspected_by"]

        I1 --> I2 --> I3 --> I4 --> I5 --> I6 --> I7 --> I8
    end
```

## 5. 前端架構設計（Nuxt SPA + 純 Vuetify）

### 5.1 模式設定與核心套件選型

* **運作模式**：於 `nuxt.config.ts` 明確設定 `ssr: false`，以純靜態 SPA 建置（`nuxt generate`），由 Nginx for Windows 或 IIS 託管，徹底免除 Node.js SSR 伺服器維運負擔。

* **純 UI 框架與樣式策略**：採用 **純 Vuetify（`vuetify-nuxt-module` + `@mdi/font`）**，**不引入 Tailwind CSS**，全站版面間距與彈性排版直接使用 Vuetify 內建 Spacing / Flex 工具類別（如 `pa-4`、`ga-3`、`d-flex`、`align-center`），徹底避免雙 CSS 框架樣式衝突。

  * **全域高密度與語系強制設定**：於 `vuetifyOptions` 強制設定 `locale: { locale: 'zhHant' }`，並於全域 `defaults` 針對表單與表格元件統一設定 **`density: 'compact'`**（含 `VTextField`、`VSelect`、`VAutocomplete`、`VDataTableServer`、`VBtn` 等），最大化資料密集型 ERP 畫面可視資訊量。

* **表單驗證**：統一採用 **`vee-validate` + `@vee-validate/zod` + `zod`**，將所有表單欄位規則（如進貨數量正整數、盤盈 `on_hand == 0` 單位成本必填、銷退驗收 `good_qty + defective_qty == return_qty`）宣告為可重用之 TypeScript Zod Schema。

* **資料表格**：所有分頁列表頁統一採用 **`<v-data-table-server>`**，透過 `@update:options` 直接綁定後端 `page`（1-based）與 `size` 參數，對接後端 `PageResponse<T>`。

* **首頁儀表板圖表**：採用 **`echarts` + `vue-echarts`**，**強制使用按需引入（Tree-shaking）**（僅註冊 `CanvasRenderer`、`LineChart`、`BarChart`、`GridComponent`、`TooltipComponent`、`LegendComponent`），嚴禁全量 `import * as echarts` 膨脹 SPA Bundle 體積。

### 5.2 目錄結構與狀態管理

```text
frontend/
├── nuxt.config.ts          # ssr: false, vuetify-nuxt-module (density: 'compact', zhHant), runtimeConfig.public.apiBase
├── plugins/
│   └── echarts.ts          # ECharts 按需註冊 (echarts/core + 所需 Chart/Component)
├── types/                  # 與後端 DTO / PageResponse<T> 1:1 對應的 TypeScript Interface
├── schemas/                # Zod + Vee-Validate 表單驗證規則集中定義
├── utils/
│   └── apiClient.ts        # 封裝 $fetch：自動注入 Bearer JWT、處理 401 登出、統一解析 ErrorResponse
├── stores/                 # Pinia Stores
│   ├── auth.ts             # Token 持久化 (localStorage) 與使用者資訊
│   └── masterCache.ts      # 輕量快取啟用中之廠商清單（減少重複下拉選單請求）
├── composables/
│   ├── useAsyncAction.ts   # 統一全域 <v-overlay> Loading 遮罩與按鈕防連點封裝
│   └── useSkuLookup.ts     # 廠商貨號 / 內部貨號防抖（Debounce）反查邏輯
├── components/
│   ├── dashboard/
│   │   ├── SalesTrendChart.vue           # 近 30 日已完成訂單營收/毛利趨勢圖 (vue-echarts)
│   │   └── TopSkuBarChart.vue            # 近 30 日熱銷 SKU Top 10 長條圖 (vue-echarts)
│   ├── catalog/SpuSkuMatrixForm.vue      # SPU/SKU 顏色×尺碼矩陣快速展開建檔元件
│   ├── common/SkuSearchSelect.vue        # 支援輸入廠商貨號即時帶出內部 SKU 的 <v-autocomplete>
│   └── sales/ShopeeImportWizard.vue      # 蝦皮 Excel 匯入精靈與異常補綁定介面
└── pages/
    ├── index.vue           # 首頁營運儀表板（營運警示 KPI 卡片 + ECharts 趨勢與熱銷 Top 10）
    ├── login.vue
    ├── catalog/            # SPU/SKU 管理、廠商管理、廠商貨號與蝦皮映射管理
    ├── inventory/          # 即時庫存總覽（含缺口警示）、庫存流水、盤點調整單
    ├── purchasing/         # 進貨單、付款核銷、廠商退貨與儲值金帳本、營業費用
    └── sales/              # 蝦皮匯入精靈、銷售訂單查詢、銷貨退回待驗收作業
```

### 5.3 關鍵 UX 與防呆實作設計

1. **全域/按鈕級防連點封裝（`useAsyncAction`）**：

   * 所有過帳、作廢、核銷、驗收與匯入按鈕皆綁定 `const { loading, execute } = useAsyncAction()`，按鈕強制設為 `<v-btn :loading="loading" :disabled="loading">`。

   * 針對「進貨過帳」、「進貨作廢」、「蝦皮整批匯入」等高風險寫入操作，同步觸發全域 `<v-overlay persistent>` + `<v-progress-circular indeterminate>` 全螢幕鎖定遮罩，徹底杜絕重複點擊。

2. **首頁營運儀表板（`pages/index.vue`）**：

   * 載入即呼叫 `GET /api/v1/dashboard/summary`，上方呈現 4 張營運警示 KPI `<v-card>`（待採購缺口 SKU 數、待驗收銷退單數、待確認匯款筆數/金額、本月已完成訂單數與單據毛利加總），點擊警示卡片可直接帶篩選條件跳轉至對應作業頁（例如點擊缺口數跳轉庫存頁並自動篩選 `available < 0`）。

   * 下方以 Vuetify `<v-row>` / `<v-col>` 並排呈現「近 30 日已完成訂單營收與毛利趨勢（雙系列折線/柱狀圖）」與「近 30 日熱銷 SKU Top 10（橫向長條圖）」。

3. **SPU / SKU 矩陣快速建檔 UI（`SpuSkuMatrixForm`）**：

   * 使用者填寫 SPU 基本資訊後，於「顏色標籤區（`<v-combobox chips multiple>`）」與「尺碼標籤區」輸入選項。

   * 前端即時執行笛卡爾積（$\text{顏色} \times \text{尺碼}$）展開預覽表格，自動依規則預填 `internal_sku_code`（如 `{SPU_CODE}-{COLOR}-{SIZE}`，允許手動微調）與預設售價，並由 `vee-validate` + `zod` 驗證無重複貨號後，一次送出批次建立 SPU 與所有 SKU。

4. **廠商貨號反查元件（`SkuSearchSelect`）**：

   * 基於 `<v-autocomplete>` 封裝，嵌入於「新增進貨單明細」與「庫存查詢」頁面。

   * 使用者輸入關鍵字（300ms Debounce）後呼叫 `GET /api/v1/skus/lookup?q={keyword}&supplierId={id}`，同時比對 `supplier_sku_code`、`internal_sku_code` 與 SPU 品名；選取後自動帶入內部 SKU 與歷史參考進價。

5. **蝦皮 Excel 匯入精靈（`ShopeeImportWizard`）**：

   * 使用 `<v-tabs>` 區分 **Tab 1 欄位對照設定**（維護 `excel_column_mappings`，含 `SELLER_COIN_CASHBACK`）與 **Tab 2 上傳與預檢匯入**（`<v-file-input accept=".xlsx">`）。

   * 若回傳 `PHASE_1_UNBOUND_SKU`：於畫面呈現所有未綁定清單表格，每列右側提供 **「立即綁定」按鈕**，點擊開啟 `<v-dialog>` 搜尋內部 SKU 完成綁定（呼叫 `POST /api/v1/mappings/shopee`），待全部綁定打勾後，使用者可直接點擊 **「重新匯入原檔案」**（前端暫存 `File` 物件，免重新選檔）。

   * 若回傳 `PHASE_2_INSUFFICIENT_STOCK`：清晰列出所有缺貨訂單編號、缺貨 SKU、需求數、目前 `on_hand` 與缺口數，提供快速連結跳轉至「新增進貨單」或「庫存調整單（盤盈）」補齊庫存後再重新匯入。

## 6. V1.0 RESTful API 契約總覽

所有 API 皆以 `/api/v1` 為前綴，除 `/api/v1/auth/login` 外皆須攜帶 `Authorization: Bearer <JWT>`；所有列表分頁 API 統一接收 `page`（1-based）與 `size` 並回傳 `PageResponse<T>`。

### 6.1 認證模組（Auth）

| HTTP Method | URL Path | 功能說明 | 關鍵防呆 / 鎖定備註 |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/login` | 使用者登入取得 JWT Access Token | 驗證 `is_active = 1` 與 BCrypt 密碼；失敗次數限流 |
| `GET` | `/api/v1/auth/me` | 取得當前登入使用者資訊 | 驗證 Token 有效性 |

### 6.2 商品主檔與映射模組（Catalog & Mappings）

| HTTP Method | URL Path | 功能說明 | 關鍵防呆 / 鎖定備註 |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/spus` | 分頁查詢 SPU 與旗下 SKU 列表 | 支援關鍵字、啟用狀態篩選 |
| `POST` | `/api/v1/spus/batch-matrix` | 建立 SPU 並批次展開建立 SKU 矩陣 | 單一 `@Transactional` 同步建立 `spus`、`skus` 與初始為 0 之 `sku_inventories` |
| `PUT` | `/api/v1/spus/{spuId}` | 更新 SPU 基本資訊或停用（`is_active`） | 嚴禁硬刪除 |
| `POST` | `/api/v1/spus/{spuId}/skus` | 為既有 SPU 新增單一或多個 SKU | 檢核 `internal_sku_code` 唯一性，同步初始化 `sku_inventories` |
| `PATCH` | `/api/v1/skus/{skuId}/status` | 停用或啟用 SKU（`is_active`） | 嚴禁硬刪除 |
| `GET` | `/api/v1/skus/lookup` | 模糊/精確反查 SKU（支援廠商貨號） | 同時搜尋 `supplier_sku_code`、`internal_sku_code`、SPU 品名 |
| `GET` / `POST` / `PUT` | `/api/v1/suppliers` | 廠商主檔查詢、新增、更新與停用 | 嚴禁硬刪除 |
| `GET` / `POST` / `PATCH` | `/api/v1/mappings/supplier-skus` | 維護廠商貨號多對多映射與停用 | 檢核 `(supplier_id, sku_id, supplier_sku_code)` 唯一性 |
| `GET` / `POST` / `PATCH` | `/api/v1/mappings/shopee` | 維護蝦皮 `商品ID_規格ID` 映射與停用 | 檢核 `shopee_item_model_code` 唯一性 |

### 6.3 庫存與盤點調整模組（Inventory & Adjustments）

| HTTP Method | URL Path | 功能說明 | 關鍵防呆 / 鎖定備註 |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/inventories` | 分頁查詢即時三段式庫存與成本總覽 | 回傳 `on_hand`、`reserved`、即時計算 `available = on_hand - reserved`（支援篩選缺口 `available < 0`）與 `avg_unit_cost` |
| `GET` | `/api/v1/inventories/{skuId}/ledger` | 分頁查詢單一 SKU 庫存異動流水帳 | 唯讀查詢 `inventory_ledger` |
| `GET` | `/api/v1/inventory-adjustments` | 分頁查詢庫存調整單（含期初開帳） | 唯讀查詢，已過帳禁止編輯 |
| `POST` | `/api/v1/inventory-adjustments` | 建立並直接過帳庫存調整單 | 依 `sku_id ASC` 鎖定 `sku_inventories`；`SURPLUS` 且 `on_hand == 0` 強制輸入單位成本；`DEFICIT`/`SCRAP` 檢核 `on_hand >= qty`；絕不觸碰應收/應付帳款 |

### 6.4 採購、付款、退貨與儲值金模組（Purchasing & Supplier Credit）

| HTTP Method | URL Path | 功能說明 | 關鍵防呆 / 鎖定備註 |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/purchase-orders` | 分頁查詢進貨單列表（含已付/未付狀態） | 支援廠商、狀態、日期篩選 |
| `GET` | `/api/v1/purchase-orders/{poId}` | 查詢進貨單明細、關聯付款與儲值金折抵 | 唯讀查詢 |
| `POST` | `/api/v1/purchase-orders` | 建立並直接過帳進貨單 | 依 `sku_id ASC` 鎖定 `sku_inventories`；重算移動平均成本；寫入 `inventory_ledger` |
| `POST` | `/api/v1/purchase-orders/{poId}/void` | 作廢已過帳進貨單 | **嚴格三層加鎖：`suppliers` → `purchase_orders` → `sku_inventories`（`sku_id ASC`）**；雙重檢核（無有效付款與淨儲值金折抵、庫存不穿底）；維持 `avg_unit_cost` 並認列作廢價差 |
| `POST` | `/api/v1/purchase-orders/{poId}/payments` | 建立廠商現金或匯款付款紀錄 | 先鎖 `purchase_orders`（`UPDLOCK, ROWLOCK`）檢核 `POSTED` 與不超付；現金直接 `RECONCILED`；匯款為 `PENDING_CONFIRMATION` |
| `POST` | `/api/v1/purchase-payments/{paymentId}/reconcile` | 手動確認匯款已入帳並核銷 | **先鎖 `purchase_payments`（`UPDLOCK, ROWLOCK`）**；僅允許 `PENDING_CONFIRMATION` $\rightarrow$ `RECONCILED` |
| `POST` | `/api/v1/purchase-payments/{paymentId}/void` | 作廢付款紀錄 | **先鎖 `purchase_payments`（`UPDLOCK, ROWLOCK`）**；標記 `VOIDED`，供進貨單作廢前置解除金流鎖定 |
| `POST` | `/api/v1/purchase-orders/{poId}/credit-offset` | 使用廠商儲值金折抵進貨單 | **先鎖 `suppliers` 再鎖 `purchase_orders`**；檢核餘額與應付餘額；於 `supplier_credit_ledger` 寫入負數 `PURCHASE_OFFSET` |
| `POST` | `/api/v1/purchase-orders/{poId}/credit-offset/reverse` | 沖正進貨單之儲值金折抵 | **先鎖 `suppliers` 再鎖 `purchase_orders`**；寫入正數 `VOID_REVERSAL` 還原儲值金 |
| `GET` | `/api/v1/purchase-returns` | 分頁查詢廠商退貨單 | 唯讀查詢，已過帳禁止編輯 |
| `POST` | `/api/v1/purchase-returns` | 建立並過帳廠商退貨單 | **先鎖 `suppliers`，再依 `sku_id ASC` 鎖 `sku_inventories`**；檢核 `on_hand >= qty`；以當下 `avg_unit_cost` 扣減庫存成本；寫入 `PURCHASE_RETURN` 儲值金與 `PURCHASE_RETURN_VARIANCE` 價差 |
| `GET` | `/api/v1/suppliers/{supplierId}/credit-ledger` | 分頁查詢廠商儲值金餘額與完整不可變動明細 | 唯讀查詢 `supplier_credit_ledger` |
| `POST` | `/api/v1/suppliers/{supplierId}/credit-ledger/manual` | 手動登錄期初儲值金或提領/呆帳沖銷 | **先鎖定 `suppliers` 列**；僅允許 `OPENING_BALANCE`（正）或 `WITHDRAWAL_WRITEOFF`（負，檢核餘額 $\ge 0$） |

### 6.5 費用與價差模組（Finance — V1.0 範圍內）

| HTTP Method | URL Path | 功能說明 | 關鍵防呆 / 鎖定備註 |
| :--- | :--- | :--- | :--- |
| `GET` / `POST` | `/api/v1/operating-expenses` | 分頁查詢與登錄進貨運費及雜費 | 獨立記為營業費用，不分攤至 SKU 單位成本 |
| `GET` | `/api/v1/cost-variances` | 分頁查詢進貨退回價差與進貨作廢價差紀錄 | 唯讀稽核查詢 |

### 6.6 蝦皮匯入、銷售與銷貨退回模組（Sales & Returns）

| HTTP Method | URL Path | 功能說明 | 關鍵防呆 / 鎖定備註 |
| :--- | :--- | :--- | :--- |
| `GET` / `PUT` | `/api/v1/shopee/column-mappings` | 讀取與更新蝦皮 Excel 欄位標題對照表 | 確保所有必填系統欄位皆有對應標題（含 `SELLER_COIN_CASHBACK`） |
| `POST` | `/api/v1/shopee/import` | 上傳並執行蝦皮 Excel 兩階段整批匯入 | `multipart/form-data`；Phase 1 預檢未知狀態與未綁定編碼直接阻斷，並執行同單重複商品聚合與費用 `abs()` 正規化；Phase 2 依 `sku_id ASC` 批次上鎖，任一缺貨全批 Rollback 並回傳完整異常清單 |
| `GET` | `/api/v1/sales-orders` | 分頁查詢銷售訂單主檔與單筆毛利 | 支援狀態、訂單編號、`completed_at` 區間篩選（Java 層換算為 UTC `[startUtc, endUtc)`） |
| `GET` | `/api/v1/sales-orders/{orderId}` | 查詢單筆銷售訂單完整費用與明細快照 | 顯示鎖定之 `unit_cost_snapshot`、`total_cogs` 與 `gross_profit` |
| `GET` | `/api/v1/sales-returns` | 分頁查詢銷貨退回單（預設篩選待驗收） | 支援 `PENDING_INSPECTION` / `COMPLETED` 篩選 |
| `POST` | `/api/v1/sales-returns/{returnId}/inspect` | 人工驗收結案銷貨退回單 | 先鎖 `sales_returns`（`UPDLOCK, ROWLOCK`）檢核 `PENDING_INSPECTION`；檢核 `good + defective == return_qty`；再依 `sku_id ASC` 鎖 `sku_inventories`；良品以 `original_unit_cost` 回沖移動平均，瑕疵品不回 `on_hand` |

### 6.7 首頁營運儀表板模組（Dashboard）

| HTTP Method | URL Path | 功能說明 | 關鍵統計口徑與範圍備註 |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/dashboard/summary` | 取得首頁營運警示 KPI 與近 30 日銷售趨勢/熱銷排行 | 唯讀彙總查詢，回傳：<br/>1. **營運警示 KPI**：待採購缺口 SKU 數（`on_hand - reserved < 0`）、待驗收銷退單數（`PENDING_INSPECTION`）、待確認匯款筆數與總金額（`PENDING_CONFIRMATION`）、本月已完成訂單數與單據毛利（`gross_profit`）加總。<br/>2. **圖表資料**：近 30 日每日已完成訂單營收（`product_total_amount`）與毛利趨勢、近 30 日熱銷 SKU Top 10（**嚴格依淨銷量 `SUM(quantity - returned_quantity)` 排行**）。<br/>**時間區間與範圍紅線**：所有銷售統計嚴格以 `status = 'COMPLETED'` 為條件，並於 Java 層將台灣時區（`Asia/Taipei`）之「本月」與「近 30 日」起迄日換算為 **UTC 半開區間 `[startUtc, endUtc)`** 傳入 SQL 查詢 `completed_at`（確保命中索引）；不涉及完整月度財務損益表。 |