# 跨階段交接文件（HANDOFF.md）

* **目前完成階段**：V1.0 全 5 階段開發完成，並通過 SIT Round 1～3 驗測結案（Release-Ready；真實加密 `.xlsx` 解密匯入已由操作員本機人工確認成功）
* **最後更新時間**：2026-12-17

---

## 1. 已完成之功能模組與 API 清單

### 1.1 後端核心模組（`backend/`，Phase 1～3 + V3 商品圖片補丁 + SIT Round 1～2 修復強化）
* **認證（`auth`）**：`POST /api/v1/auth/login`、`GET /api/v1/auth/me`
* **商品主檔、圖片上傳與多維映射（`catalog`）**：
  * `POST /api/v1/uploads/product-image`（`multipart/form-data` 欄位 `file`，限 JPEG/PNG/WebP 且 `<= 5MB`，回傳 `/uploads/products/{uuid}.{ext}`）
  * `GET /api/v1/spus`、`POST /api/v1/spus/batch-matrix`、`PUT /api/v1/spus/{spuId}`、`POST /api/v1/spus/{spuId}/skus`
  * `PATCH /api/v1/skus/{skuId}/status`、`PATCH /api/v1/skus/{skuId}/image`、`GET /api/v1/skus/lookup`
  * `GET /api/v1/suppliers`、`POST /api/v1/suppliers`、`PUT /api/v1/suppliers/{supplierId}`
  * `GET /api/v1/mappings/supplier-skus`、`POST /api/v1/mappings/supplier-skus`、`PATCH /api/v1/mappings/supplier-skus/{mappingId}`
  * `GET /api/v1/mappings/shopee`、`POST /api/v1/mappings/shopee`、`PATCH /api/v1/mappings/shopee/{mappingId}`
* **三段式庫存與盤點調整（`inventory`）**：
  * `GET /api/v1/inventories`、`GET /api/v1/inventories/{skuId}/ledger`
  * `GET /api/v1/inventory-adjustments`、`POST /api/v1/inventory-adjustments`
* **採購、付款、退貨、儲值金帳本與費用/價差（`purchasing` & `finance`）**：
  * `GET /api/v1/purchase-orders`、`GET /api/v1/purchase-orders/{poId}`、`POST /api/v1/purchase-orders`、`POST /api/v1/purchase-orders/{poId}/void`
  * `POST /api/v1/purchase-orders/{poId}/payments`、`POST /api/v1/purchase-payments/{paymentId}/reconcile`、`POST /api/v1/purchase-payments/{paymentId}/void`
  * `POST /api/v1/purchase-orders/{poId}/credit-offset`、`POST /api/v1/purchase-orders/{poId}/credit-offset/reverse`
  * `GET /api/v1/purchase-returns`、`POST /api/v1/purchase-returns`
  * `GET /api/v1/suppliers/{supplierId}/credit-ledger`、`POST /api/v1/suppliers/{supplierId}/credit-ledger/manual`
  * `GET /api/v1/operating-expenses`、`POST /api/v1/operating-expenses`、`GET /api/v1/cost-variances`
* **通路匯入、銷售訂單與銷退驗收（`sales`）**：
  * `GET /api/v1/shopee/column-mappings`、`PUT /api/v1/shopee/column-mappings`、`POST /api/v1/shopee/import`
  * `GET /api/v1/sales-orders`、`GET /api/v1/sales-orders/{orderId}`
  * `GET /api/v1/sales-returns`、`POST /api/v1/sales-returns/{returnId}/inspect`
  * **SIT 強化行為**：
    * `POST /api/v1/shopee/import` 新增選填參數 `password`（純記憶體解密，嚴禁寫入日誌或資料庫）；支援 `WorkbookFactory.create(stream, password)`，遇加密檔缺密碼／錯密碼分別回傳 HTTP `400` `EXCEL_PASSWORD_REQUIRED` / `EXCEL_PASSWORD_INCORRECT`，損毀檔回傳統一中文 `INVALID_EXCEL_FILE`（不洩漏 POI 英文細節）。
    * 狀態與提醒規則：`已完成(鑑賞期內)` 納管映射為 `COMPLETED`（維持空白 `退貨數量` 視為 `0`、不誤建銷退單）；匯入成功回應新增向下相容欄位 `manualReviewOrders`（當原始狀態為 `已完成(鑑賞期內)` 或 `return_shipping_fee > 0` 且總 `returned_quantity == 0` 時提醒人工核對）。
* **首頁營運儀表板（`dashboard`）**：`GET /api/v1/dashboard/summary`
* **基礎衛生強化**：
  * `GlobalExceptionHandler` 新增 HTTP `405`（`METHOD_NOT_ALLOWED`）與 `404`（`NOT_FOUND`）處理並改記 `WARN`（無 `ERROR` 堆疊）。
  * `ApparelErpApplication` 排除 `UserDetailsServiceAutoConfiguration`，消除預設隨機密碼警告與 `inMemoryUserDetailsManager` 註冊。

### 1.2 前端 Nuxt SPA 模組（`frontend/`，Phase 4A + 4B + SIT Round 1～2 UI／基礎設施收斂）
* **基礎設施與網路層**：
  * `ssr: false`、純 Vuetify 3（Light Theme、`zhHant`、全域 `density: 'compact'`）、ECharts 按需註冊、`utils/formatters.ts`（`Asia/Taipei`）、`types/` 與 `schemas/`（零 `any`）。
  * `nuxt.config.ts`：`runtimeConfig.public.apiBase` 改讀 `NUXT_PUBLIC_API_BASE || ''`（正式靜態建置預設同源 `""`）；開發期 Vite Proxy 獨立讀 `NUXT_DEV_API_PROXY || 'http://127.0.0.1:8080'`。
  * `utils/apiClient.ts`：純 `$fetch`，非開發模式強制將 `127.0.0.1` / `localhost` 降級為 `""`；`401` 導轉改於 `await $fetch(...)` 前擷取 `useRouter()` 並備援 `navigateTo('/login', { replace: true })`。
* **UI 與互動強化**：
  * `components/sales/OrderImportWizard.vue`：新增純記憶體「報表密碼（選填）」欄（`type="password"`、顯示/隱藏切換、`autocomplete="off"`、`clearable`、錯密碼自動聚焦、換檔清空、補綁重匯沿用），以及「需人工核對退貨狀況」提醒卡。
  * 首頁 KPI 三項金額（待確認匯款、本月營收、本月毛利）統一顯示至小數點後兩位；窄視窗（`1024px`）完成抽屜層級與響應式寬度（`z-index: 2400`、`max-width: calc(100vw - 24px)`）、側邊欄寬度 `244` / 縮排 `28px`、關鍵欄位 `text-no-wrap` 優化。
* **共 15 個頁面路由（1 個登入頁 + 14 個登入後業務路由）**：
  * 登入頁（1）：`pages/login.vue`
  * 首頁（1）：`pages/index.vue`
  * 商品與映射（4）：`pages/catalog/spus.vue`、`pages/catalog/suppliers.vue`、`pages/catalog/supplier-mappings.vue`、`pages/catalog/channel-mappings.vue`
  * 庫存管理（2）：`pages/inventory/index.vue`、`pages/inventory/adjustments.vue`
  * 採購與帳務（4）：`pages/purchasing/orders.vue`、`pages/purchasing/returns.vue`、`pages/purchasing/credits.vue`、`pages/purchasing/expenses.vue`
  * 銷售管理（3）：`pages/sales/import.vue`、`pages/sales/orders.vue`、`pages/sales/returns.vue`

### 1.3 部署、資安與測試紀錄資產（`scripts/`、`.gitignore` & `docs/`）
* **每日自動備份與異地同步**：
  * `scripts/daily_backup.ps1`：相容 Windows PowerShell 5.1，宣告 `$ErrorActionPreference = "Stop"`、全流程 `try/catch` 與每次外部指令 `$LASTEXITCODE -ne 0` 檢核；執行 SQL Server Express 相容之完整備份（無 `COMPRESSION`）+ `RESTORE VERIFYONLY WITH CHECKSUM`、以 `7z.exe`（優先）或 `Compress-Archive` 壓縮並移除原始 `.bak`、自動清理本地超過 7 天舊壓縮檔、透過 `rclone` 加密同步資料庫壓縮檔與 `C:\ApparelERP\uploads\` 商品圖片至異地儲存，失敗時依設定發送 Telegram Bot / Discord Webhook / Email 告警。
  * `scripts/backup.env.example`：零明文密鑰之備份、rclone 與告警設定檔範本。
  * `scripts/register_backup_task.ps1`：以 `Register-ScheduledTask` 註冊每日 `03:00` 最高權限背景執行之 Windows 排程任務。
* **NSSM 服務註冊與發布部署**：
  * `scripts/backend.env.example`：後端環境變數範本（`SPRING_DATASOURCE_*`、`JWT_SECRET`、`ERP_INIT_ADMIN_*`、`ERP_UPLOAD_DIR`）。
  * `scripts/install_services.ps1`：透過 NSSM 註冊 `ApparelErpBackend`（鎖定 `-Duser.timezone=UTC`、開機自啟、日誌輪轉、異常重啟與外部環境變數注入）與 `ApparelErpNginx`。
  * `scripts/deploy_release.ps1`：自動化建置 `backend/`（`mvn clean package -DskipTests`）與 `frontend/`（`npm run generate`）、停止服務、備份舊 JAR 並更新 `C:\ApparelERP\backend\apparel-erp.jar` 與 `C:\ApparelERP\frontend\public`、重啟服務並執行本機健康檢查（`http://127.0.0.1:8080/v3/api-docs`）。
* **Nginx for Windows 反向代理範本**：
  * `scripts/nginx.conf.template`：監聽 `443 ssl`（附 `80` 強制 301 導向 HTTPS）、`client_max_body_size 20M;`、託管 Nuxt 靜態檔（`try_files $uri $uri/ /200.html;`）、`/api/` 反向代理至 `http://127.0.0.1:8080`（含 `X-Real-IP`/`X-Forwarded-For`/`X-Forwarded-Proto`）、`/uploads/` 直接靜態映射至 `C:/ApparelERP/uploads/` 並限制僅允許 `GET/HEAD`。
* **部署維運手冊、版控資安與結案報告索引**：
  * `docs/DEPLOYMENT_WINDOWS.md`：涵蓋初次安裝清單（JDK 21、SQL Server 僅監聽 `127.0.0.1:1433`、NSSM、Nginx、7-Zip、rclone crypt）、Windows 防火牆規則（僅開放 `443`/`80`，封鎖外部 `8080`/`1433`）、首次部署與升級回滾步驟，以及完整災難還原演練 SOP（還原至測試庫 `ApparelERP_RestoreTest` 驗證資料完整性 + 還原 `uploads/` 目錄驗證）。
  * 根目錄 `.gitignore`：已補齊涵蓋 `*.env`、`scripts/backend.env`、`!*.env.example`、`docs/shopee/`、`*.xlsx`、`*.xls`、`*.bak`、`*.7z`、`rclone.conf`、`backend/target/`、`frontend/node_modules/`、`frontend/.nuxt/`、`frontend/.output/`、`frontend/dist/`、`.DS_Store`、`Thumbs.db`。
  * 結案報告索引：`docs/SIT_REPORT.md`（SIT Round 1～3 實測與回歸報告）、`docs/FIX_REPORT.md`（SIT Round 2 修復與驗證報告）。

---

## 2. 已執行之 Flyway Migration 版本號

* **最新腳本檔名**：`backend/src/main/resources/db/migration/V3__add_product_images.sql`（Phase 5 與 **SIT Round 1～3 修復期間無新增或修改任何資料庫 Schema / Migration**）
* **既有腳本**：`V1__init_schema.sql`、`V2__seed_excel_column_mappings.sql`、`V3__add_product_images.sql`
* **實際執行驗證狀態**：已於真實 Microsoft SQL Server 16.0 測試庫 `ApparelERP_Test` 通過 `flyway_schema_history`（version `1`、`2`、`3` 均 `success = 1`）校驗。
* **核心資料表異動摘要**：
  * `V1__init_schema.sql`：建立 6 支單據序號 `SEQUENCE` 與全系統 20 張資料表。
  * `V2__seed_excel_column_mappings.sql`：寫入 19 筆預設通路欄位標題對照種子資料（18 必填 + 1 選填）。
  * `V3__add_product_images.sql`：於 `dbo.spus` 與 `dbo.skus` 新增 `image_url NVARCHAR(500) NULL`。

---

## 3. 已通過之測試項目

* **PowerShell 5.1 語法解析驗證（Phase 5 新增腳本全數檢查）**：
  * `[System.Management.Automation.Language.Parser]::ParseFile`：**4 / 4 通過（0 語法錯誤）**：
    * `scripts/daily_backup.ps1`（PASS, 0 syntax errors）
    * `scripts/register_backup_task.ps1`（PASS, 0 syntax errors）
    * `scripts/install_services.ps1`（PASS, 0 syntax errors）
    * `scripts/deploy_release.ps1`（PASS, 0 syntax errors）
* **後端單元與真實 SQL Server 整合測試（於 `backend/` 執行 `mvn test`）**：
  * **BUILD SUCCESS — 45 passed, 0 failed, 0 errors, 0 skipped**，涵蓋全部 8 支測試類別：
    * `GlobalExceptionHandlerIntegrationTest`
    * `InventoryCostCalculatorTest`
    * `Phase2AuditEdgeCaseIntegrationTest`
    * `Phase2PurchasingFinanceIntegrationTest`
    * `Phase2SqlServerIntegrationTest`
    * `Phase3AuditEdgeCaseIntegrationTest`
    * `Phase3SalesDashboardIntegrationTest`（含新增之加密 `.xlsx` 密碼保護與 `已完成(鑑賞期內)` 人工核對提醒整合測試）
    * `ProductImageSqlServerIntegrationTest`
* **前端型別檢查與靜態建置驗證（於 `frontend/` 執行）**：
  * `npx nuxi typecheck`：**通過（Exit Code 0，0 errors）**。
  * `npm run generate`：**通過（Exit Code 0）**，成功編譯純靜態 SPA 並預渲染 18 條路由（含 `index.html`、`200.html`、`404.html`）。
  * 靜態產物驗證：`frontend/.output/public/200.html` 中 `window.__NUXT__.config.public.apiBase` 為 `""`，無 `/_nuxt/@vite/client` 或本機路徑殘留。

### SIT Round 1～3 驗測結案摘要

| 輪次 | 驗測重點與結果 | 發現與收斂狀態 |
| :--- | :--- | :--- |
| **Round 1** | 核心帳務、三段式庫存、採購作廢雙重防呆、蝦皮兩階段匯入與儀表板端對端實測，**P0 = 0** | 發現 `SIT-001`～`SIT-005`，全數於 Round 1 修復並在 Round 2 驗證 **PASS** |
| **Round 2** | 唯讀盤點 `docs/shopee/` 60 份實檔（11 份未加密 + 49 份加密）並完成 36 筆真實訂單 Python／SQL Server 交叉核對 **0 差異** | 發現 `SIT2-001`～`SIT2-005`（P0 = 0），全數於 `docs/FIX_REPORT.md` 修復完成 |
| **Round 3** | 針對 `SIT2-001`～`SIT2-005` 執行 API／SQL／瀏覽器全數回歸與基礎冒煙確認 | `SIT2-001`～`SIT2-005` 全數回歸 **PASS**，新發現問題 **P0: 0 / P1: 0 / P2: 0**；真實加密 `.xlsx` 解密匯入已由操作員本機人工確認成功 |

* **保留之邊界／未自動化子項說明**：
  1. 瀏覽器沙盒人工竄改 `localStorage` 觸發 401 導回 `/login` 未自動化實測（API 401、未登入直訪導回 `/login` 與 `utils/apiClient.ts` 同步擷取 `useRouter()` 程式碼皆已確認）。
  2. 專案尚未執行 `git init`，待初始化倉庫後補跑 `git check-ignore -v` 驗證。
  3. 自動化 Round 3 不持有真實報表密碼，僅驗證無密碼／假錯密碼／程式化加密檔；真實加密 `.xlsx` 解密匯入已由操作員本機人工確認成功。

---

## 4. 下一階段（Next Phase）起手式與注意事項

1. **V1.0 交付狀態**：Phase 1～Phase 5 全階段已交付完成，並通過 45 項後端自動化測試、前端型別／靜態建置與 SIT Round 1～3 驗測結案，系統已具備上線條件（Release-Ready）。
2. **正式機上線前人工檢查清單（依 `docs/DEPLOYMENT_WINDOWS.md` 執行）**：
   * **確認正式埠號一致（重要提醒）**：本機開發／SIT 期間 `127.0.0.1:8080` 曾被無關 `python` 程序佔用而改用 `8081`；正式範本（`scripts/nginx.conf.template`、`scripts/backend.env.example`、`scripts/deploy_release.ps1` 健康檢查）維持統一 `8080`。上線前須先確認正式機 `8080` 未被佔用，否則須同步將 `backend.env`、`nginx.conf`、`deploy_release.ps1` 健康檢查與防火牆封鎖規則對齊為同一埠號。
   * **初始化 Git 倉庫與防洩漏雙重確認**：執行 `git init` 後，於首次 `git add` / `commit` 前執行 `git check-ignore -v docs/shopee/Order.all.20261201_20261203.xlsx`（或任一真實 `.xlsx`）與 `git status`，確認 `docs/shopee/`、`*.xlsx` 與所有 `*.env` 皆未被追蹤，再建立 `v1.0.0` 基線提交與 Tag。
   * 複製 `scripts/backend.env.example` → `C:\ApparelERP\scripts\backend.env` 與 `scripts/backup.env.example` → `C:\ApparelERP\scripts\backup.env`，替換所有 `__REPLACE...__` 占位符並以 `icacls` 鎖定 ACL。
   * 確認 SQL Server 僅監聽 `127.0.0.1:1433`，並於 Windows 防火牆僅開放 `443`/`80`、封鎖外部 `8080`/`1433`。
   * 設定 `C:\ApparelERP\nginx\nginx.conf`（替換網域與有效 TLS 憑證）後以 `nginx.exe -t` 驗證語法，再依序執行 `install_services.ps1` → `deploy_release.ps1` → `register_backup_task.ps1`。
   * 上線首週內手動觸發一次 `ApparelERP-DailyBackup` 排程，並依 `docs/DEPLOYMENT_WINDOWS.md` 第 6 節完成首次 `ApparelERP_RestoreTest` 與 `uploads/` 災難還原演練，確認備份與告警管道（Telegram / Discord / Email）皆正常運作。
3. **後續維護紅線提醒**：
   * 任何資料庫結構異動一律透過新增 Flyway 腳本（`V4__*.sql` 起）執行，嚴禁手動修改正式庫 Schema。
   * 嚴禁在版本庫提交 `.env`、`rclone.conf` 或任何正式密碼／憑證私鑰；備份 SQL 維持不加 `COMPRESSION` 以確保 SQL Server Express 相容性。
   * 嚴禁提交 `docs/shopee/` 或任何含買家個資之 `*.xlsx` / `*.xls`。
   * 報表解密密碼僅限記憶體處理，嚴禁寫入 Log、DB 或前端持久化儲存。
