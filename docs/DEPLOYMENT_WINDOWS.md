# 服飾零售業進銷存 ERP — Windows 原生部署與災難還原維運手冊

* **適用版本**：V1.0
* **部署架構**：單機 Windows 原生環境（Windows Server 或 Windows 10/11 Pro），結合原生 SQL Server、JDK 21 + NSSM、Nginx for Windows 與 Windows 工作排程器。
* **維運原則**：純 Windows 原生服務（不使用容器化或虛擬子系統）、所有密鑰與連線字串皆透過外部 `.env` 與環境變數注入（嚴禁寫死於程式碼或腳本）、後端時區強制鎖定 `UTC`。

---

## 1. 目錄結構規劃

部署主機統一以 `C:\ApparelERP` 為根目錄：

```text
C:\ApparelERP\
├── backend\
│   └── apparel-erp.jar           # Spring Boot Fat JAR（deploy_release.ps1 自動更新）
├── frontend\
│   └── public\                   # Nuxt 靜態 SPA 產物（.output/public）
├── uploads\                      # 商品圖片本機儲存目錄（Nginx 靜態映射 + rclone 每日異地同步）
├── backups\                      # SQL Server 本機壓縮備份（保留最近 7 天）
├── certs\                        # HTTPS TLS 憑證（fullchain.pem / privkey.pem）
├── config\
│   └── rclone.conf               # rclone 與 rclone crypt 設定檔
├── nginx\
│   └── nginx.conf                # 由 scripts\nginx.conf.template 調整產生
├── logs\                         # NSSM stdout/stderr、Nginx 與每日備份日誌
└── scripts\
    ├── daily_backup.ps1          # 每日自動備份與異地同步腳本
    ├── backup.env                # 備份設定檔（嚴禁納入版本控管）
    └── backend.env               # 後端服務環境變數（嚴禁納入版本控管）
```

---

## 2. 初次安裝清單（Prerequisites）

### 2.1 JDK 21（執行後端與 Maven 編譯）
1. 安裝官方 **JDK 21**（建議 Eclipse Temurin 21 或 Microsoft Build of OpenJDK 21）。
2. 設定系統環境變數 `JAVA_HOME` 並將 `%JAVA_HOME%\bin` 加入系統 `PATH`。
3. 驗證：
   ```powershell
   java -version
   ```
4. 若部署機同時負責編譯，另安裝 **Apache Maven**（3.9+）與 **Node.js**（20 LTS+）。

### 2.2 Microsoft SQL Server（Express / Standard 皆相容）
1. 安裝原生 **Microsoft SQL Server**（Express 或 Standard）以及 **SQL Server Command Line Utilities (`sqlcmd`)**。
2. **強制僅監聽 `127.0.0.1:1433`（網路隔離關鍵）**：
   * 開啟 **SQL Server Configuration Manager** → **SQL Server Network Configuration** → **Protocols for `<InstanceName>`**。
   * 啟用 **TCP/IP**，點擊右鍵 **Properties** → 切換至 **IP Addresses** 頁籤：
     * 將 `IP1`～`IPn` 中非 `127.0.0.1` 的網卡設為 `Active = No`、`Enabled = No`。
     * 將 `127.0.0.1`（或 `IPAll` 搭配防火牆鎖死）設定為：
       * **TCP Dynamic Ports**：清空（留白）
       * **TCP Port**：`1433`
   * 若無外部連線需求，將 **SQL Server Browser** 服務設為停用。
   * 重啟 SQL Server 服務，並驗證僅監聽本機回環介面：
     ```powershell
     Get-NetTCPConnection -LocalPort 1433 -State Listen | Format-Table LocalAddress, LocalPort, State, OwningProcess
     ```
3. 建立正式資料庫與應用程式專用帳號（以 `sqlcmd` 或 SSMS 執行，請替換強密碼）：
   ```sql
   CREATE DATABASE [ApparelERP] COLLATE Chinese_Taiwan_Stroke_CI_AS;
   GO

   CREATE LOGIN [apparel_erp_app] WITH PASSWORD = N'__REPLACE_WITH_STRONG_DB_PASSWORD__', CHECK_POLICY = ON;
   GO

   USE [ApparelERP];
   GO
   CREATE USER [apparel_erp_app] FOR LOGIN [apparel_erp_app];
   ALTER ROLE [db_owner] ADD MEMBER [apparel_erp_app];
   GO
   ```
   > **說明**：應用程式首次啟動時由 Flyway 自動執行 `V1__init_schema.sql`～`V3__add_product_images.sql` 建表與寫入預設對照資料，請勿手動建立資料表。

### 2.3 NSSM（Non-Sucking Service Manager）
1. 下載官方 64-bit `nssm.exe`，放置於 `C:\Tools\nssm\nssm.exe`（或加入系統 `PATH`）。

### 2.4 Nginx for Windows
1. 下載官方穩定版 Nginx for Windows，解壓至 `C:\nginx\`（確保存在 `C:\nginx\nginx.exe`）。
2. 將專案之 `scripts\nginx.conf.template` 複製至 `C:\ApparelERP\nginx\nginx.conf`：
   * 將 `{{ERP_DOMAIN}}` 替換為實際網域名稱或內部主機名稱。
   * 將有效 TLS 憑證與私鑰放置於 `C:\ApparelERP\certs\fullchain.pem` 與 `C:\ApparelERP\certs\privkey.pem`。
3. 驗證設定語法：
   ```powershell
   C:\nginx\nginx.exe -p C:\nginx -t -c C:\ApparelERP\nginx\nginx.conf
   ```

### 2.5 7-Zip 與 rclone（含 `rclone crypt` 端對端加密）
1. 安裝 **7-Zip**（預設路徑 `C:\Program Files\7-Zip\7z.exe`）；若未安裝，備份腳本會自動降級使用 PowerShell `Compress-Archive`。
2. 下載 **rclone** for Windows，放置於 `C:\Tools\rclone\rclone.exe`。
3. 建立異地儲存與加密層（以 Cloudflare R2 / AWS S3 / Backblaze B2 為例）：
   ```powershell
   C:\Tools\rclone\rclone.exe config --config C:\ApparelERP\config\rclone.conf
   ```
   * **步驟 A**：建立底層物件儲存 Remote（例如命名為 `r2raw`，設定 Endpoint、Access Key 與 Bucket）。
   * **步驟 B**：建立 `crypt` 類型 Remote（例如命名為 `r2crypt`），`remote` 指向 `r2raw:<your-bucket>/apparel-erp-enc`，設定高強度加密密碼與 Salt。
   * **重要**：請將 `rclone.conf` 中的加密密碼與 Salt 另行安全備份至離線密碼管理器；遺失加密密碼將無法解密異地備份檔。
   * **異地端保留策略（Lifecycle Rule）**：請於物件儲存後台針對 `db/` 路徑設定 Lifecycle Rule（建議每日備份保留 30 天、每月 1 號保留 12 個月）。

### 2.6 設定檔與權限收斂（零明文密鑰原則）
1. 複製設定範本並填入正式環境值：
   * `scripts\backend.env.example` → `C:\ApparelERP\scripts\backend.env`
     * 產生高強度 `JWT_SECRET`（至少 32 位元組，建議 64 字元十六進位字串）：
       ```powershell
       -join ((1..32) | ForEach-Object { "{0:x2}" -f (Get-Random -Maximum 256) })
       ```
     * 設定 `SPRING_DATASOURCE_URL`、`SPRING_DATASOURCE_USERNAME`、`SPRING_DATASOURCE_PASSWORD`、`ERP_INIT_ADMIN_USERNAME`、`ERP_INIT_ADMIN_PASSWORD`、`ERP_UPLOAD_DIR=C:\ApparelERP\uploads`。
   * `scripts\backup.env.example` → `C:\ApparelERP\scripts\backup.env`
     * 設定 SQL Server 連線、rclone 加密目標（`RCLONE_DB_REMOTE`、`RCLONE_UPLOADS_REMOTE`）與失敗告警管道（僅支援 `telegram`、`discord` 或 `email`）。
   * 複製 `scripts\daily_backup.ps1` → `C:\ApparelERP\scripts\daily_backup.ps1`。
2. **鎖定敏感設定檔 ACL**（僅限 Administrators 與 SYSTEM 可讀寫）：
   ```powershell
   foreach ($secretFile in @(
       "C:\ApparelERP\scripts\backend.env",
       "C:\ApparelERP\scripts\backup.env",
       "C:\ApparelERP\config\rclone.conf"
   )) {
       icacls $secretFile /inheritance:r /grant:r "Administrators:(F)" "SYSTEM:(F)"
   }
   ```

---

## 3. Windows 防火牆規則（網路隔離鐵律）

* **僅對外開放**：TCP `443`（HTTPS）與 TCP `80`（強制 301 導向 HTTPS）。
* **嚴禁對外開放**：TCP `8080`（Spring Boot API）與 TCP `1433`（SQL Server）。

以系統管理員身分執行 PowerShell 設定防火牆：

```powershell
# 1. 允許對外 HTTPS (443) 與 HTTP 導向 (80)
New-NetFirewallRule -DisplayName "ApparelERP - Allow HTTPS (443)" -Direction Inbound -Protocol TCP -LocalPort 443 -Action Allow
New-NetFirewallRule -DisplayName "ApparelERP - Allow HTTP Redirect (80)" -Direction Inbound -Protocol TCP -LocalPort 80 -Action Allow

# 2. 明確封鎖外部對 8080 與 1433 的連入（雙重防線，與 127.0.0.1 綁定互補）
New-NetFirewallRule -DisplayName "ApparelERP - Block External Backend (8080)" -Direction Inbound -Protocol TCP -LocalPort 8080 -RemoteAddress Any -Action Block
New-NetFirewallRule -DisplayName "ApparelERP - Block External SQL Server (1433)" -Direction Inbound -Protocol TCP -LocalPort 1433 -RemoteAddress Any -Action Block
```

驗證現行規則與監聽埠：
```powershell
Get-NetFirewallRule -DisplayName "ApparelERP*" | Format-Table DisplayName, Direction, Action, Enabled
```

---

## 4. 首次部署、服務註冊與排程啟用

以下指令均須於**系統管理員 PowerShell** 執行（假設專案原始碼位於 `C:\projects\apparel_erp`）：

### 4.1 註冊 NSSM Windows Services
```powershell
& C:\projects\apparel_erp\scripts\install_services.ps1 `
    -NssmPath "C:\Tools\nssm\nssm.exe" `
    -NginxExe "C:\nginx\nginx.exe" `
    -BackendEnvFile "C:\ApparelERP\scripts\backend.env"
```
確認事項：
* `ApparelErpBackend` 已設定 `-Duser.timezone=UTC`、開機自啟、stdout/stderr 日誌輪轉與崩潰自動重啟。
* `ApparelErpNginx` 已設定開機自啟與崩潰自動重啟。

### 4.2 編譯並發布 V1.0 正式版
```powershell
& C:\projects\apparel_erp\scripts\deploy_release.ps1 `
    -RepoRoot "C:\projects\apparel_erp" `
    -DeployRoot "C:\ApparelERP"
```
腳本會依序執行：
1. `backend/` 執行 `mvn clean package -DskipTests` 產出 Fat JAR。
2. `frontend/` 執行 `npm run generate` 產出靜態 SPA（`.output/public`）。
3. 停止 `ApparelErpNginx` 與 `ApparelErpBackend`。
4. 備份舊版 JAR（`apparel-erp.jar.prev`）、更新 `apparel-erp.jar` 與 `C:\ApparelERP\frontend\public`。
5. 啟動 `ApparelErpBackend`，自動輪詢本機健康檢查 `http://127.0.0.1:8080/v3/api-docs` 直到回傳 `HTTP 200`，再啟動 `ApparelErpNginx`。

### 4.3 註冊每日 03:00 自動備份排程並執行首次試跑
```powershell
& C:\projects\apparel_erp\scripts\register_backup_task.ps1 `
    -ScriptPath "C:\ApparelERP\scripts\daily_backup.ps1" `
    -TriggerTime "03:00"

# 立即手動觸發一次驗證完整備份、壓縮與雙重異地同步（DB + uploads）
Start-ScheduledTask -TaskName "ApparelERP-DailyBackup"
```
檢視 `C:\ApparelERP\logs\daily_backup_YYYYMMDD.log`，確認出現 `=== Apparel ERP daily backup & off-site sync SUCCEEDED ===`。

---

## 5. 日常升級部署與快速回滾

### 5.1 版本升級步驟
1. 升級前先手動執行一次備份確認當下可還原：
   ```powershell
   & C:\ApparelERP\scripts\daily_backup.ps1 -EnvFile "C:\ApparelERP\scripts\backup.env"
   ```
2. 拉取最新已驗收之原始碼版本。
3. 執行發布腳本：
   ```powershell
   & C:\projects\apparel_erp\scripts\deploy_release.ps1
   ```
   > 若新版本包含新的 Flyway Migration（`V{n}__*.sql`），後端啟動時會自動套用；若 `backend-stderr.log` 出現 Flyway 錯誤，請立即切回舊版並依第 6 節還原資料庫。

### 5.2 快速回滾（僅限無破壞性 Schema 變更時）
```powershell
Stop-Service -Name ApparelErpNginx -Force
Stop-Service -Name ApparelErpBackend -Force
Copy-Item -LiteralPath "C:\ApparelERP\backend\apparel-erp.jar.prev" -Destination "C:\ApparelERP\backend\apparel-erp.jar" -Force
Start-Service -Name ApparelErpBackend
Start-Service -Name ApparelErpNginx
```

---

## 6. 災難還原演練 SOP（Disaster Recovery Drill）

> **建議頻率**：每季至少執行一次不影響正式庫的還原演練，確保異地加密備份檔、解密金鑰、`uploads/` 圖片與還原流程 100% 可用。

### 步驟 1：從異地儲存下載最新加密備份並解壓縮
```powershell
$drillDir = "C:\ApparelERP\restore_test"
New-Item -ItemType Directory -Path $drillDir -Force | Out-Null

# 1. 列出異地最新資料庫備份檔
C:\Tools\rclone\rclone.exe ls --config C:\ApparelERP\config\rclone.conf r2crypt:apparel-erp/db

# 2. 下載指定壓縮檔（請替換為實際檔名，例如 ApparelERP_20261217_030001.7z）
$archiveName = "ApparelERP_YYYYMMDD_HHMMSS.7z"
C:\Tools\rclone\rclone.exe copy --config C:\ApparelERP\config\rclone.conf "r2crypt:apparel-erp/db/$archiveName" $drillDir

# 3. 解壓縮取得 .bak（若為 .zip 則改用 Expand-Archive）
& "C:\Program Files\7-Zip\7z.exe" x (Join-Path $drillDir $archiveName) "-o$drillDir" -y
```

### 步驟 2：查詢 `.bak` 邏輯檔名與校驗完整性
```powershell
$bakPath = (Get-ChildItem -LiteralPath $drillDir -Filter "*.bak" | Select-Object -First 1).FullName

sqlcmd -S "127.0.0.1,1433" -E -b -Q "RESTORE VERIFYONLY FROM DISK = N'$bakPath' WITH CHECKSUM;"
sqlcmd -S "127.0.0.1,1433" -E -b -Q "RESTORE FILELISTONLY FROM DISK = N'$bakPath';"
```
記下回傳的兩個 `LogicalName`（通常為 `ApparelERP` 與 `ApparelERP_log`）。

### 步驟 3：還原至獨立測試庫 `ApparelERP_RestoreTest`（不碰正式庫）
確認 SQL Server 服務帳號對 `$drillDir` 具有讀寫權限後執行還原：
```sql
RESTORE DATABASE [ApparelERP_RestoreTest]
FROM DISK = N'C:\ApparelERP\restore_test\ApparelERP_YYYYMMDD_HHMMSS.bak'
WITH
    MOVE N'ApparelERP'     TO N'C:\ApparelERP\restore_test\ApparelERP_RestoreTest.mdf',
    MOVE N'ApparelERP_log' TO N'C:\ApparelERP\restore_test\ApparelERP_RestoreTest_log.ldf',
    RECOVERY,
    REPLACE,
    STATS = 10;
GO
```

### 步驟 4：資料庫完整性與業務帳本核對
於 `ApparelERP_RestoreTest` 執行以下驗證查詢：
```sql
USE [ApparelERP_RestoreTest];
GO

-- 1. 資料庫實體頁與索引完整性檢查
DBCC CHECKDB ([ApparelERP_RestoreTest]) WITH NO_INFOMSGS;

-- 2. 確認 Flyway 版本歷程全數成功
SELECT installed_rank, version, description, success, installed_on
FROM dbo.flyway_schema_history
ORDER BY installed_rank;

-- 3. 核對核心主檔與不可變動帳本筆數與最新異動時間（UTC）
SELECT 'spus'                   AS tbl, COUNT(*) AS cnt, MAX(updated_at) AS latest_utc FROM dbo.spus
UNION ALL
SELECT 'skus',                  COUNT(*), MAX(updated_at) FROM dbo.skus
UNION ALL
SELECT 'sku_inventories',       COUNT(*), MAX(updated_at) FROM dbo.sku_inventories
UNION ALL
SELECT 'inventory_ledger',      COUNT(*), MAX(created_at) FROM dbo.inventory_ledger
UNION ALL
SELECT 'purchase_orders',       COUNT(*), MAX(created_at) FROM dbo.purchase_orders
UNION ALL
SELECT 'sales_orders',          COUNT(*), MAX(created_at) FROM dbo.sales_orders
UNION ALL
SELECT 'supplier_credit_ledger',COUNT(*), MAX(created_at) FROM dbo.supplier_credit_ledger;
```
確認 `DBCC CHECKDB` 零錯誤、Flyway 版本齊全，且各核心表筆數與最新時間點符合預期。

### 步驟 5：演練還原 `uploads/` 商品圖片目錄
```powershell
$uploadsRestoreDir = "C:\ApparelERP\restore_test\uploads"
New-Item -ItemType Directory -Path $uploadsRestoreDir -Force | Out-Null

C:\Tools\rclone\rclone.exe copy --config C:\ApparelERP\config\rclone.conf r2crypt:apparel-erp/uploads $uploadsRestoreDir --stats-one-line

# 比對還原之圖片檔案總數與本機 uploads 目錄是否一致
$restoredCount = (Get-ChildItem -LiteralPath $uploadsRestoreDir -Recurse -File).Count
$liveCount = (Get-ChildItem -LiteralPath "C:\ApparelERP\uploads" -Recurse -File -ErrorAction SilentlyContinue).Count
Write-Output "Restored uploads files: $restoredCount | Live uploads files: $liveCount"
```
隨機抽開 2～3 張還原目錄內的商品圖片，確認圖檔完整可開啟。

### 步驟 6：演練結案清理
```sql
-- 刪除測試還原資料庫
USE [master];
GO
ALTER DATABASE [ApparelERP_RestoreTest] SET SINGLE_USER WITH ROLLBACK IMMEDIATE;
DROP DATABASE [ApparelERP_RestoreTest];
GO
```
```powershell
Remove-Item -LiteralPath "C:\ApparelERP\restore_test" -Recurse -Force
```

### 步驟 7：正式環境災難切換（僅於主機硬碟損毀或正式庫毀損時執行）
1. 停止服務：`Stop-Service ApparelErpNginx, ApparelErpBackend -Force`。
2. 依上述步驟 1～2 取得最新驗證通過之 `.bak`，還原覆蓋正式庫 `ApparelERP`（先切 `SINGLE_USER` 並使用 `WITH REPLACE, RECOVERY`）。
3. 使用 `rclone.exe sync --config C:\ApparelERP\config\rclone.conf r2crypt:apparel-erp/uploads C:\ApparelERP\uploads` 還原完整商品圖片目錄。
4. 啟動服務：`Start-Service ApparelErpBackend, ApparelErpNginx`，驗證 `http://127.0.0.1:8080/v3/api-docs` 與透過 HTTPS 登入首頁儀表板、商品圖與最新訂單紀錄皆正常。
