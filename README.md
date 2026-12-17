# 服飾零售進銷存 ERP（apparel_erp）

專為**純網店服飾零售、單一倉庫、單人可長期維護**所打造的單體式（Monolith）內部進銷存與帳務管理系統（V1.0）。系統以資料與帳務絕對正確性為核心目標，完整涵蓋商品主檔、三段式庫存、採購與儲值金帳務、蝦皮通路 Excel 兩階段匯入、銷退驗收與營運儀表板。

---

## 1. 專案定位與核心功能模組

- **業務規模定位**：純網店服飾零售、單一倉庫，約 500 款 SPU（~3,000 活躍 SKU）、日均約 10 筆訂單，無實體門市。
- **核心功能模組**：
  1. **認證與權限（`auth`）**：無狀態 JWT 認證（`POST /api/v1/auth/login`、`GET /api/v1/auth/me`）、登入失敗限流、首次啟動空表自動初始化管理員。
  2. **商品主檔 SPU / SKU 與多維映射（`catalog`）**：SPU（款號）與 SKU（顏色 × 尺碼）批次矩陣建立、全局唯一內部貨號（`internal_sku_code`）、廠商多對多貨號映射、蝦皮商品編碼（`商品ID_規格ID`）映射；所有主檔採軟停用（`is_active`），嚴禁硬刪除。
  3. **商品圖片上傳（`uploads`）**：支援 JPEG / PNG / WebP（上限 5MB）本機靜態儲存，供 SPU 與 SKU 圖片管理並由 Nginx `/uploads/` 唯讀提供。
  4. **三段式庫存與盤點調整（`inventory`）**：追蹤實際庫存（`on_hand >= 0`）、鎖定數量（`reserved >= 0`）與可售數量（`available = on_hand - reserved`，允許負數代表缺口），支援盤盈（`SURPLUS`）、盤虧（`DEFICIT`）、報廢（`SCRAP`）調整單、移動加權平均成本計算與完整異動流水帳。
  5. **採購、付款、退貨、儲值金帳本與費用／價差（`purchasing` & `finance`）**：進貨單建單與雙重防呆作廢、採購付款建立／核銷／作廢、廠商退貨單、不可變動供應商儲值金帳本（抵扣／沖銷／人工調整）、營業費用紀錄與成本價差稽核。
  6. **通路 Excel 兩階段匯入與銷退驗收（`sales`）**：
     - 支援可設定之 19 欄蝦皮報表欄位標題對照（18 必填 + 1 選填）。
     - 支援選填「報表密碼」純記憶體解密受密碼保護之 `.xlsx` 檔案（嚴禁寫入日誌、資料庫或瀏覽器持久化儲存）。
     - 兩階段原子性匯入（Phase 1 預檢未綁定 SKU 與狀態、Phase 2 悲觀鎖定與整批交易回滾）；已納管 `已完成(鑑賞期內)` 狀態（映射為 `COMPLETED`）並對可能含退貨運費但退貨數為 0 之訂單產出非阻斷人工核對提醒（`manualReviewOrders`）。
     - 銷貨退回單人工驗收（區分良品回倉與瑕疵報廢）。
  7. **首頁營運儀表板（`dashboard`）**：待確認匯款、本月已完成訂單營收與毛利 KPI（統一兩位小數）、銷售趨勢與熱銷 SKU 圖表。

---

## 2. 技術棧與架構紅線

| 層級 | 技術選型 | 說明 |
| :--- | :--- | :--- |
| **後端（`backend/`）** | JDK 21 / Spring Boot 3.4.3 / 純 MyBatis 3.0.4 / SQL Server / Flyway | 單體式 REST API、原生 T-SQL 悲觀鎖、Apache POI 5.4.0 Excel 解析、JVM 強制鎖定 `-Duser.timezone=UTC` |
| **前端（`frontend/`）** | Nuxt 3 SPA（`ssr: false`） / 純 Vuetify 3 / Pinia / Vee-Validate + Zod / ECharts（按需引入） | 15 個頁面路由（1 登入頁 + 14 業務頁），純靜態編譯輸出，前端統一以 `Asia/Taipei` 顯示時間 |
| **部署與維運（`scripts/`）** | Windows 原生 + NSSM + Nginx for Windows + Task Scheduler + 7-Zip + `rclone crypt` | 單機原生 Windows Service 託管，SQL Server 僅監聽 `127.0.0.1:1433`，每日 03:00 自動備份並加密異地同步 |

### 架構紅線
- **嚴守單體式架構**：全系統為單一後端 Fat JAR + 單一靜態 SPA + 單一 SQL Server 資料庫。
- **零非必要中間件**：嚴禁引入微服務、Docker / WSL2 容器化、Redis 或 Kafka / RabbitMQ 等訊息佇列，以降低單人長期維運風險。

---

## 3. 本機開發與環境設定

### 前置工具需求
- **JDK 21**（如 Eclipse Temurin 21）與 **Apache Maven 3.9+**
- **Node.js 20 LTS+** 與 **npm**
- **Microsoft SQL Server**（Express 或 Standard 皆相容，本機僅需監聽 `127.0.0.1:1433`）

### 環境變數設定
請勿於程式碼或版本庫內寫入任何真實帳密。開發與部署均透過外部 `.env` 範本複製後填入環境變數：
- 後端設定範本：[scripts/backend.env.example](scripts/backend.env.example)（含 `SERVER_PORT`、`ERP_UPLOAD_DIR`、`SPRING_DATASOURCE_*`、`JWT_SECRET`、`ERP_INIT_ADMIN_*`）
- 備份設定範本：[scripts/backup.env.example](scripts/backup.env.example)（含 SQL Server 連線、保留天數、`rclone crypt` 目標與 Telegram / Discord / Email 告警）

### 後端開發與測試（`backend/`）
```powershell
cd backend

# 執行單元與真實 SQL Server 整合測試（V1.0 基準：45 passed, 0 failed, 0 errors, 0 skipped）
mvn test

# 打包可執行 Fat JAR（略過測試）
mvn clean package -DskipTests
```
> 提醒：啟動後端 JVM 時務必加上 `-Duser.timezone=UTC`；若本機預設埠 `8080` 被其他服務佔用，可透過 `SERVER_PORT` 調整並同步對齊前端開發 Proxy。

### 前端開發與靜態建置（`frontend/`）
```powershell
cd frontend
npm install

# 本機開發（預設代理 /api 與 /uploads 至 http://127.0.0.1:8080，可依需要覆寫）
$env:NUXT_DEV_API_PROXY = "http://127.0.0.1:8080"
npm run dev

# 型別檢查
npx nuxi typecheck

# 正式純靜態 SPA 建置（請確保 NUXT_PUBLIC_API_BASE 未設為本機 URL，輸出至 .output/public）
npm run generate
```

---

## 4. 打包、部署與災難還原

完整的單機 Windows 原生安裝、防火牆隔離（僅開 `443` / `80`，封鎖 `8080` / `1433`）、服務註冊、升級回滾與災難還原演練 SOP（含 `ApparelERP_RestoreTest` 測試庫還原與 `uploads/` 圖片還原），請參閱 [docs/DEPLOYMENT_WINDOWS.md](docs/DEPLOYMENT_WINDOWS.md)。

### Release 產物部署目錄對應
從 GitHub Release 取得建置產物並完成 `SHA256SUMS.txt` 校驗後，對應部署路徑如下：
- `apparel-erp-1.0.0.jar` → `C:\ApparelERP\backend\apparel-erp.jar`
- `apparel-erp-frontend-v1.0.zip`（解壓內容直接放置） → `C:\ApparelERP\frontend\public\`
- `apparel-erp-deploy-v1.0.zip` → 包含以下維運腳本與範本：
  - `scripts/install_services.ps1`：以 NSSM 註冊 `ApparelErpBackend`（鎖定 `-Duser.timezone=UTC`）與 `ApparelErpNginx`。
  - `scripts/deploy_release.ps1`：自動化建置、備份舊 JAR、更新前後端產物、重啟服務並執行 `/v3/api-docs` 健康檢查。
  - `scripts/daily_backup.ps1`：每日 SQL Server 完整備份（Express 相容無 `COMPRESSION`）+ `RESTORE VERIFYONLY WITH CHECKSUM` + 7-Zip 壓縮 + `rclone crypt` 異地同步資料庫與 `uploads/` + 失敗告警。
  - `scripts/register_backup_task.ps1`：註冊每日 `03:00` Windows 工作排程器備份任務。
  - `scripts/nginx.conf.template`：HTTPS 443 / HTTP 301、`/api/` 反向代理與 `/uploads/` 唯讀靜態映射範本。
  - `scripts/backend.env.example`、`scripts/backup.env.example`：環境設定範本。

---

## 5. 資安與資料維護注意事項

- **嚴禁提交機敏檔案與個資**：`.gitignore` 已排除 `*.env`、`*.env.local`、`scripts/backend.env`、`scripts/backup.env`、`rclone.conf`、`docs/shopee/`、`*.xlsx`、`*.xls`、`*.bak`、`*.7z`、`certs/`、`backups/`、`uploads/`、`logs/` 與 TLS 私鑰。任何真實帳密、金鑰、憑證與含買家個資報表皆嚴禁納入 Git。
- **報表密碼純記憶體解密**：蝦皮加密 `.xlsx` 的解密密碼僅於請求生命週期中存在於記憶體，嚴禁寫入應用程式日誌、資料庫或瀏覽器持久化儲存。
- **Flyway Schema 演進紀律**：V1.0 基線包含 `V1__init_schema.sql`、`V2__seed_excel_column_mappings.sql`、`V3__add_product_images.sql`。後續任何資料庫結構異動一律新增 `V4__*.sql` 起之 Flyway Migration，嚴禁手動修改正式庫 Schema。
- **主檔嚴禁硬刪除**：SPU、SKU、供應商與各類映射表僅允許停用（`is_active = 0`），以保全歷史進銷存與帳務可追溯性。

---

## 6. 核心文件索引

| 文件 | 說明 |
| :--- | :--- |
| [docs/SPEC.md](docs/SPEC.md) | V1.0 系統規格書（商業邏輯、帳務公式與系統邊界 SSOT） |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 系統架構設計、資料庫 Schema、API 契約與悲觀鎖規範 |
| [CONVENTIONS.md](CONVENTIONS.md) | 前後端開發規範與專案慣例 |
| [HANDOFF.md](HANDOFF.md) | V1.0 全階段交付清單、測試摘要與上線前檢查事項 |
| [docs/DEPLOYMENT_WINDOWS.md](docs/DEPLOYMENT_WINDOWS.md) | Windows 原生部署、防火牆規則與災難還原演練手冊 |
| [docs/SIT_REPORT.md](docs/SIT_REPORT.md) | SIT Round 1～3 系統整合測試與回歸驗測報告 |
| [docs/FIX_REPORT.md](docs/FIX_REPORT.md) | SIT Round 2 問題修復與驗證報告 |
| [docs/GITHUB_REPORT.md](docs/GITHUB_REPORT.md) | GitHub Private 倉庫建立、打包校驗與 `v1.0` Release 發布報告 |
