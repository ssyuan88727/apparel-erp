# GitHub 倉庫發布與 v1.0 Release 執行報告（GITHUB_REPORT.md）

---

## 1. 執行摘要

| 項目 | 實測結果 |
| :--- | :--- |
| **執行日期時間** | `2026-12-17 16:30–16:42 (UTC+8)` |
| **整體狀態** | **`SUCCESS`** |
| **Repository URL** | `https://github.com/ssyuan88727/apparel-erp` |
| **倉庫隱私屬性（`isPrivate`）** | **`true`（Private）** |
| **預設分支** | `main` |
| **`v1.0` Release Commit SHA** | `6d2924abd322eef0dc31a06c8508c68bbc714dd0` |
| **Git Tag 名稱** | `v1.0`（附註標籤：`Apparel ERP v1.0`，指向上述初始提交且未移動） |
| **GitHub Release URL** | `https://github.com/ssyuan88727/apparel-erp/releases/tag/v1.0` |
| **GitHub Release Title** | `v1.0` |

---

## 2. 環境與資安預檢結果

### 2.1 工具與登入狀態
- **Git 版本**：`git version 2.52.0.windows.1`
- **Git 身分設定**：`user.name` 與 `user.email` 皆已設定（已驗證非空）
- **GitHub CLI（`gh`）版本**：`gh version 2.106.0 (2026-11-25)`
- **GitHub CLI 登入驗證**：已登入 `github.com` 帳號 `ssyuan88727`（Active account: `true`，Protocol: `https`，Token scopes: `gist`, `read:org`, `repo`）
- **既有倉庫檢查**：初始檢查確認 `ssyuan88727/apparel-erp` 尚未存在，於 Step 4 以 `--private` 屬性新建並於 Step 5 透過 `gh repo view --json nameWithOwner,isPrivate,url` 覆核確認 `isPrivate: true`

### 2.2 `.gitignore` 覆核與補充差異
- 預檢發現專案根目錄存在本機測試用商品圖片目錄 `uploads/products/*.jpg`，且原 `.gitignore` 尚未涵蓋憑證私鑰、日誌、備份目錄、`uploads/`、`scripts/backup.env`、`*.env.local` 與暫存 SIT 腳本。
- 依資安規範，在不移除任何既有規則的前提下，補充以下規則至根目錄 `.gitignore`：
  ```diff
   # Environment secrets
   *.env
  +*.env.local
   scripts/backend.env
  +scripts/backup.env
   !*.env.example

   # Sensitive reports & personal data
   docs/shopee/
   *.xlsx
   *.xls

  -# Backups & credentials
  +# Backups, certificates, logs & runtime uploads
   *.bak
   *.7z
   rclone.conf
  +*.pem
  +*.key
  +*.pfx
  +*.p12
  +*.jks
  +certs/
  +backups/
  +uploads/
  +*.log
  +logs/
  +
  +# Temporary SIT scripts
  +sit*_*.py
  +sit*_*.json
  ```

### 2.3 `git check-ignore -v` 實際輸出
```text
.gitignore:9:docs/shopee/	docs/shopee/Order.all.20261201_20261203.xlsx
.gitignore:4:scripts/backend.env	scripts/backend.env
.gitignore:24:uploads/	uploads/products/0e08f253-1116-46bb-9c6e-bae955b5e460.jpg
```
上述 3 項檢查之 Exit Code 皆為 `0`。

### 2.4 敏感檔案與文件內容掃描結果
- **Staged 檔案總數與資安覆核**：`git add .` 後共 312 個 staged 檔案；逐一比對禁止清單（`docs/shopee/`、`*.xlsx`、`*.xls`、`*.env` 排除 `*.env.example`、`rclone.conf`、`backend/target/`、`frontend/node_modules/`、`frontend/.output/`、`frontend/.nuxt/`、`*.bak`、`*.7z`、`*.pem`、`*.key`、`*.pfx`、`*.p12`、`*.jks`、`*.log`、`uploads/`、`certs/`、`backups/`、`logs/`、`sit*_*.py`、`sit*_*.json`），違規命中數為 **`0`**。
- **核心文件掃描**：檢查 `HANDOFF.md`、`CONVENTIONS.md`、`docs/DEPLOYMENT_WINDOWS.md`、`docs/SPEC.md`、`docs/ARCHITECTURE.md`、`docs/FIX_REPORT.md`、`docs/SIT_REPORT.md`，確認**零**明文密碼、密鑰、Token、真實連線字串或買家個資（僅含 `__REPLACE_WITH_...__` 範本占位符）。

---

## 3. `README.md` 建立摘要

已於專案根目錄建立繁體中文 `README.md`，結構與連結核對如下：
1. **專案定位與核心功能模組**：涵蓋認證、商品主檔 SPU/SKU 與多維映射、商品圖片上傳、三段式庫存與盤點調整、採購／付款／退貨／不可變動儲值金帳本／營業費用與價差、蝦皮 Excel 兩階段匯入（含選填密碼記憶體解密、`已完成(鑑賞期內)` 納管與人工核對提醒）與銷退驗收、首頁營運儀表板。
2. **技術棧與架構紅線**：後端（JDK 21 / Spring Boot 3.4.3 / 純 MyBatis 3.0.4 / SQL Server / Flyway）、前端（Nuxt 3 SPA `ssr: false` / 純 Vuetify 3 / Pinia / Vee-Validate + Zod / ECharts 按需引入）、部署（Windows 原生 + NSSM + Nginx for Windows + Task Scheduler + 7-Zip + `rclone crypt`），並重申單體式與無容器／無 Redis／無 MQ 紅線。
3. **本機開發與環境設定**：前置工具需求、`scripts/backend.env.example` 與 `scripts/backup.env.example` 範本參照、後端 `mvn test`（45 passed）與 `mvn clean package -DskipTests`、前端 `NUXT_DEV_API_PROXY`、`npx nuxi typecheck` 與 `npm run generate`。
4. **打包、部署與災難還原**：指向 `docs/DEPLOYMENT_WINDOWS.md`，條列 Release 產物部署目錄對應（`C:\ApparelERP\backend\apparel-erp.jar`、`C:\ApparelERP\frontend\public\`）與 `scripts/` 各腳本用途。
5. **資安與資料維護注意事項**：禁止提交敏感檔與個資、報表密碼僅記憶體解密、Flyway Schema 異動一律自 `V4__*.sql` 起、主檔嚴禁硬刪除。
6. **核心文件索引連結核對**：已依專案實際路徑確認並連結 `docs/SPEC.md`、`docs/ARCHITECTURE.md`、`CONVENTIONS.md`、`HANDOFF.md`、`docs/DEPLOYMENT_WINDOWS.md`、`docs/SIT_REPORT.md`、`docs/FIX_REPORT.md`、`docs/GITHUB_REPORT.md`。

---

## 4. 專案打包與產物覆核結果

### 4.1 建置指令與靜態產物檢查
- **後端打包**（`backend/` 執行 `mvn clean package -DskipTests`）：**Exit Code `0`**（`BUILD SUCCESS`，產出 `backend/target/apparel-erp-1.0.0.jar`）。
- **前端打包**（`frontend/` 清除 `NUXT_PUBLIC_API_BASE` 後執行 `npm run generate`）：**Exit Code `0`**（Prerendered 18 routes，輸出至 `frontend/.output/public`）。
- **`frontend/.output/public/200.html` 核對**：確認包含 `window.__NUXT__.config={public:{apiBase:""},app:{baseURL:"/",...}}`，`apiBase` 為 `""` 且無任何 `/_nuxt/@vite/client` 或本機 URL 殘留。
- **`apparel-erp-frontend-v1.0.zip` 頂層結構覆核**：解壓頂層即為 `_nuxt`、`200.html`、`404.html`、`catalog`、`index.html`、`inventory`、`login`、`purchasing`、`sales`（無多餘外層資料夾）。

### 4.2 Release 附件檔名、大小與 GitHub 上傳驗證

| 附件檔名 | 檔案大小（Bytes） | 人類可讀大小 | GitHub Release 狀態 |
| :--- | ---: | ---: | :---: |
| `apparel-erp-1.0.0.jar` | `55,703,787` | `53.12 MB` | `uploaded`（SHA-256 吻合） |
| `apparel-erp-frontend-v1.0.zip` | `2,774,186` | `2.65 MB` | `uploaded`（SHA-256 吻合） |
| `apparel-erp-deploy-v1.0.zip` | `23,233` | `22.69 KB` | `uploaded`（SHA-256 吻合） |
| `SHA256SUMS.txt` | `281` | `281 B` | `uploaded` |

### 4.3 `SHA256SUMS.txt` 全文
```text
9dc26b2b82ec2f3c6c44dae8e81bcd9ca832da645c20fa11fa8f9c342680dcbe  apparel-erp-1.0.0.jar
358cbcad453a0c65dadbe1fabfe9a65d896553d08aa0627276c64fe35fba914f  apparel-erp-frontend-v1.0.zip
c7084cfcc5a7b805e7030ed53a0647332867591becb865f27ba840428374  apparel-erp-deploy-v1.0.zip
```

### 4.4 `apparel-erp-deploy-v1.0.zip` 完整檔名清單（嚴格白名單）
```text
DEPLOYMENT_WINDOWS.md
scripts\backend.env.example
scripts\backup.env.example
scripts\daily_backup.ps1
scripts\deploy_release.ps1
scripts\install_services.ps1
scripts\nginx.conf.template
scripts\register_backup_task.ps1
```
確認共 8 個檔案，**零** `.env`（已排除 `.env.example` 以外之 `.env`）、`rclone.conf`、`*.xlsx` 或個資檔。

---

## 5. 已發布之 `v1.0` Release Note 全文

以下為實際上傳至 GitHub Release `v1.0` 之 `RELEASE_NOTES.md` 原文：

````markdown
# 服飾零售進銷存 ERP（apparel_erp）v1.0 正式版

## 一、版本簡介

**`v1.0`** 為「服飾零售進銷存 ERP（apparel_erp）」首次正式發行版本。本系統專為**純網店服飾零售、單一倉庫、單人可長期維運**情境打造，採用高內聚單體式架構（JDK 21 / Spring Boot 3.4.3 / 純 MyBatis 3.0.4 / SQL Server / Flyway + Nuxt 3 SPA `ssr: false` / 純 Vuetify 3 / ECharts），完整涵蓋 Phase 1～5 全業務模組與 Windows 原生部署、自動化備份及災難還原方案（不使用 Docker / WSL2、Redis 或 Message Queue）。

---

## 二、核心功能亮點

- **認證與權限管理**：無狀態 JWT 認證（`POST /api/v1/auth/login`、`GET /api/v1/auth/me`）、登入失敗限流、空表首次啟動自動建立初始管理員。
- **商品主檔 SPU / SKU 矩陣與多維映射**：SPU（款號）與 SKU（顏色 × 尺碼）批次矩陣建檔、全局唯一內部貨號（`internal_sku_code`）、廠商多對多貨號映射、蝦皮商品編碼（`商品ID_規格ID`）映射；主檔全面採軟停用（`is_active`），嚴禁硬刪除。
- **商品圖片上傳與靜態託管**：支援 JPEG / PNG / WebP（上限 5MB）上傳與 SPU / SKU 綁定，由 Nginx `/uploads/` 唯讀提供。
- **三段式庫存與盤點調整**：管理 `on_hand >= 0`、`reserved >= 0`、`available = on_hand - reserved`（允許負數代表缺口），支援盤盈（`SURPLUS`）、盤虧（`DEFICIT`）、報廢（`SCRAP`）調整單、移動加權平均成本計算與異動流水帳查詢。
- **採購、付款、退貨、儲值金帳本與費用／價差**：進貨單建立與雙重防呆作廢、採購付款建立／核銷／作廢、廠商退貨單、不可變動供應商儲值金帳本（抵扣／沖銷／人工調整）、營業費用登錄與成本價差稽核。
- **蝦皮 Excel 兩階段原子性匯入**：
  - 支援 19 欄可設定之標題對照（18 必填 + 1 選填）。
  - 支援選填「報表密碼」純記憶體解密受密碼保護之 `.xlsx` 報表（嚴禁寫入日誌、資料庫或瀏覽器持久化儲存）；未帶密碼、錯密碼與損毀檔回傳明確中文錯誤碼（`EXCEL_PASSWORD_REQUIRED` / `EXCEL_PASSWORD_INCORRECT` / `INVALID_EXCEL_FILE`）。
  - 兩階段預檢與整批交易回滾（Phase 1 未綁定 SKU／狀態檢核、Phase 2 悲觀鎖定扣庫）；已納管 `已完成(鑑賞期內)` 狀態（映射為 `COMPLETED`），並針對可能含退貨運費但退貨數為 0 之訂單產出非阻斷人工核對提醒（`manualReviewOrders`）。
- **銷貨退回人工驗收**：支援退貨單人工驗收，區分良品回倉與瑕疵報廢。
- **首頁營運儀表板**：待確認匯款、本月已完成訂單營收與毛利 KPI（統一兩位小數），搭配按需引入之 ECharts 銷售趨勢與熱銷 SKU 圖表。

---

## 三、品質驗證與 SIT 結案摘要

| 驗證項目 | 結果 | 摘要說明 |
| :--- | :---: | :--- |
| **後端自動化測試（`mvn test`）** | **PASS** | `45 passed, 0 failed, 0 errors, 0 skipped`（涵蓋全部 8 支單元與真實 SQL Server 整合測試類別） |
| **前端型別檢查與靜態建置** | **PASS** | `npx nuxi typecheck`（Exit Code `0`）；`npm run generate`（Exit Code `0`，預渲染 18 條路由，`200.html` 內 `apiBase` 為 `""` 且無 `/_nuxt/@vite/client` 殘留） |
| **PowerShell 5.1 語法驗證** | **PASS** | `scripts/` 4 支 `.ps1` 腳本全數通過語法解析（4 / 4，0 語法錯誤） |
| **SIT Round 1～3 驗測結案** | **PASS** | 新發現問題 **`P0: 0 / P1: 0 / P2: 0`**；36 筆真實訂單 Python／SQL Server 交叉核對 0 差異；真實 2023～2026 加密 `.xlsx` 解密匯入已由操作員本機人工確認成功 |

### SIT 主要修復摘要
- **Round 1（`SIT-001`～`SIT-005`）**：
  - `SIT-001`：收斂 `nuxt.config.ts` 與 `apiClient.ts`，正式建置 `apiBase` 預設為 `""` 並於非開發模式自動降級本機 URL，開發 Proxy 獨立讀 `NUXT_DEV_API_PROXY`。
  - `SIT-002`：`GlobalExceptionHandler` 補齊 HTTP `405` / `404` 中文回應並改記單行 `WARN`（無 `ERROR` 堆疊）。
  - `SIT-003`：優化 `1024px` 窄視窗側邊欄寬度、抽屜層級（`z-index: 2400`）與核心列表單行防折行水平捲動。
  - `SIT-004`：修正首頁毛利 KPI 顯示至小數點後兩位。
  - `SIT-005`：排除 `UserDetailsServiceAutoConfiguration`，消除啟動隨機密碼警告。
- **Round 2（`SIT2-001`～`SIT2-005`）**：
  - `SIT2-001`：支援加密 `.xlsx` 選填密碼純記憶體解密，攔截 POI 英文例外改回統一中文錯誤碼與前端自動聚焦密碼欄。
  - `SIT2-002`：納管 `已完成(鑑賞期內)` 狀態映射為 `COMPLETED`，新增非阻斷 `manualReviewOrders` 人工核對提醒。
  - `SIT2-003`：補齊根目錄 `.gitignore` 防洩漏規則（排除 `docs/shopee/`、`*.xlsx`、`*.env`、備份、憑證、日誌與 `uploads/`）。
  - `SIT2-004`：統一首頁「待確認匯款」與本月「營收」KPI 為兩位小數，與毛利及 `DECIMAL(18, 2)` 一致。
  - `SIT2-005`：強化 `1024px` 下 `/sales/import` 未綁定清單操作欄留白與 `/purchasing/expenses` 關鍵欄位 `text-no-wrap`。

---

## 四、附件與部署對應路徑

| Release 附件 | 部署目標路徑 / 用途 |
| :--- | :--- |
| `apparel-erp-1.0.0.jar` | 複製為 `C:\ApparelERP\backend\apparel-erp.jar` |
| `apparel-erp-frontend-v1.0.zip` | 解壓最頂層檔案（`index.html`、`200.html`、`_nuxt/` 等）至 `C:\ApparelERP\frontend\public\` |
| `apparel-erp-deploy-v1.0.zip` | 含 `scripts/*.ps1`、`scripts/*.env.example`、`scripts/nginx.conf.template` 與 `DEPLOYMENT_WINDOWS.md` |
| `SHA256SUMS.txt` | 上述 3 個產物之 SHA-256 校驗碼清冊 |

### SHA-256 校驗碼與驗證指令

```text
9dc26b2b82ec2f3c6c44dae8e81bcd9ca832da645c20fa11fa8f9c342680dcbe  apparel-erp-1.0.0.jar
358cbcad453a0c65dadbe1fabfe9a65d896553d08aa0627276c64fe35fba914f  apparel-erp-frontend-v1.0.zip
c7084cfcc5a7b805e7030ed53a0647332867591becb865f27ba840428374  apparel-erp-deploy-v1.0.zip
```

下載附件後，可於 PowerShell 執行以下指令核對雜湊值：

```powershell
Get-FileHash -Algorithm SHA256 `
  .\apparel-erp-1.0.0.jar, `
  .\apparel-erp-frontend-v1.0.zip, `
  .\apparel-erp-deploy-v1.0.zip | Format-Table Hash, Path -AutoSize
```

---

## 五、首次部署與注意事項

1. **Flyway 資料庫基線**：首次啟動時自動執行 `V1__init_schema.sql`、`V2__seed_excel_column_mappings.sql` 與 `V3__add_product_images.sql`（20 張表、6 支 `SEQUENCE`、19 筆預設通路欄位對照）。後續任何結構異動一律自 **`V4__*.sql`** 起透過 Flyway 執行，嚴禁手動修改正式庫 Schema。
2. **預設埠號 `8080` 對齊提醒**：所有部署範本預設後端監聽 `127.0.0.1:8080`。上線前請確認正式機 `8080` 未被佔用；若需改埠，務必同步調整 4 處：`backend.env`（`SERVER_PORT`）、`nginx.conf`（`proxy_pass`）、`deploy_release.ps1` 健康檢查 URL 與 Windows 防火牆封鎖規則。
3. **機敏設定檔與 ACL 鎖定**：自 `backend.env.example` / `backup.env.example` 複製並替換全部 `__REPLACE...__` 占位符，並使用 `icacls` 將 `backend.env`、`backup.env` 與 `rclone.conf` 鎖定僅限 `Administrators` 與 `SYSTEM` 存取。
4. **Windows 防火牆與網路隔離**：SQL Server 強制僅監聽 `127.0.0.1:1433`；防火牆僅對外開放 TCP `443` 與 `80`，明確封鎖外部連入 `8080` 與 `1433`。
5. **首次備份與災難還原演練**：部署後請立即手動執行一次 `ApparelERP-DailyBackup` 排程，並依 `DEPLOYMENT_WINDOWS.md` 第 6 節完成首次 `ApparelERP_RestoreTest` 測試庫還原與 `uploads/` 圖片還原演練，確認異地加密備份與告警通知正常。
6. **已知驗證邊界說明**：因瀏覽器測試沙盒限制直接修改 `localStorage`，本版未於自動化瀏覽器中實測「人工竄改 `localStorage` 觸發 401 導回 `/login`」子項（API 層無效 Token 401、未登入直訪 `/` 導回 `/login` 及 `utils/apiClient.ts` 同步擷取 `useRouter()` 搭配 `navigateTo` 備援邏輯均已驗證確認）。
````

---

## 6. 異常與未完成項目

無。（備註：Step 3 首次以 PowerShell 5.1 `Compress-Archive` 壓縮時，因非互動主控台 `Write-Progress` 回報存取被拒，隨即改用 `.NET [System.IO.Compression.ZipFile]::CreateFromDirectory` 完整產出 `apparel-erp-frontend-v1.0.zip` 與 `apparel-erp-deploy-v1.0.zip`，並逐一驗證壓縮內容與 SHA-256 雜湊值無誤。）

---

## 7. 暫存清理與最終狀態確認

- **暫存目錄清理**：已排定移除 `$env:TEMP\apparel-erp-release-v1.0\`（`C:\Users\User\AppData\Local\Temp\apparel-erp-release-v1.0`）並於提交本報告前以 `Test-Path` 驗證不存在。
- **版本標籤保護**：`v1.0` Tag 維持指向初始發布提交 `6d2924abd322eef0dc31a06c8508c68bbc714dd0`，未移動或 force-push；本報告以獨立提交推送至 `main` 分支，推送後工作目錄 `git status` 保持乾淨。
