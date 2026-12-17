# SIT Round 2 修復與驗證報告

## 一、修復批次摘要

| 項目 | 說明 |
| :--- | :--- |
| **對應測試報告** | `docs/SIT_REPORT.md`（Round 2 實測報告） |
| **修復日期** | `2026-12-17` |
| **修復範圍** | `SIT2-001`～`SIT2-005`（全數 5 項一次性修復） |
| **紅線遵循確認** | 未更動任何 Flyway Migration（`V1`～`V3`）、SQL Server Schema、MyBatis Mapper XML、`InventoryCostCalculator`／三層悲觀鎖邏輯、`backend/pom.xml`、`frontend/package.json` 或 `docs/shopee/` 檔案；報表密碼僅限記憶體處理，不寫入日誌或任何持久化儲存；報告不含任何買家個資或密碼 |

### `SIT2-001`～`SIT2-005` 修復狀態對照表

| 編號 | 嚴重度 | 問題摘要 | 修復狀態 | 驗證依據 |
| :--- | :---: | :--- | :---: | :--- |
| **SIT2-001** | P1 | 加密 `.xlsx` 無法辨識且洩漏 POI 內部英文錯誤，缺少選填密碼解密能力 | **已修復** | `mvn test`（`testEncryptedExcelPasswordProtection`）PASS；實檔 `Order.all.20261201_20261203.xlsx` 不帶密碼呼叫 `POST /api/v1/shopee/import` 實測回傳 HTTP `400`、`code = "EXCEL_PASSWORD_REQUIRED"` |
| **SIT2-002** | P1 | `已完成(鑑賞期內)` 遭阻斷匯入，且空白 `退貨數量` 缺乏非阻斷人工核對提醒 | **已修復** | `mvn test`（`testCompletedInReviewStatusAndManualReviewReminder`）PASS；確認映射為 `COMPLETED`、不誤建銷退單、重匯 `已完成` 維持冪等，並回傳 `manualReviewOrders` 提醒清單 |
| **SIT2-003** | P1 | `.gitignore` 未忽略含個資之 `docs/shopee/`、`*.xlsx` 與建置產物 | **已修復** | 根目錄 `.gitignore` 已補齊所有資安與建置忽略規則（保留 `*.env`、`scripts/backend.env`、`!*.env.example`） |
| **SIT2-004** | P2 | 首頁儀表板「待確認匯款」與本月「營收」仍採整數格式，與毛利兩位小數不一致 | **已修復** | `frontend/pages/index.vue` 改為 `formatCurrency(..., 2)`；`npx nuxi typecheck` 與 `npm run generate` 皆通過 |
| **SIT2-005** | P2 | 窄視窗（`1024px`）下 `/sales/import` 未綁定操作欄貼邊、`/purchasing/expenses` 少量欄位折行 | **已修復** | 已為未綁定表操作欄加上 `text-no-wrap pr-4` 與 `min-width: 84px`，並為營業費用／成本價差列表關鍵欄位補齊 `text-no-wrap` |

---

## 二、修改檔案清單與逐項變更摘要

### A. 後端（`backend/`）
1. [ShopeeController.java](file:///c:/projects/apparel_erp/backend/src/main/java/com/apparel/erp/sales/controller/ShopeeController.java)
   - `POST /api/v1/shopee/import` 新增選填參數 `@RequestParam(value = "password", required = false) String password`，透傳至 `ShopeeImportService`（嚴禁印出密碼至日誌）。
2. [ShopeeImportService.java](file:///c:/projects/apparel_erp/backend/src/main/java/com/apparel/erp/sales/service/ShopeeImportService.java)
   - 新增支援 `password` 參數之 `importShopeeExcel(MultipartFile, String, Long)` 與 `importShopeeExcel(InputStream, String, Long)`，並保留原有 2 參數重載以維持向下相容。
   - 移除 `IOException` 回傳給前端之原始英文訊息拼接，改以 `log.warn` 記於後端並回傳統一中文錯誤訊息。
3. [ShopeeExcelParser.java](file:///c:/projects/apparel_erp/backend/src/main/java/com/apparel/erp/sales/service/ShopeeExcelParser.java)
   - **SIT2-001**：改用 `WorkbookFactory.create(excelStream, normalizedPassword)`（空白或 `null` 轉為 `null`）；明確攔截 `EncryptedDocumentException`：未帶密碼回傳 HTTP `400`、`EXCEL_PASSWORD_REQUIRED`（`此報表檔案已加密，請輸入報表密碼後重新上傳`），帶錯密碼回傳 HTTP `400`、`EXCEL_PASSWORD_INCORRECT`（`報表密碼錯誤，請確認密碼後重試`）；其他損毀檔案僅記錄 `log.warn` 並回傳統一中文 `INVALID_EXCEL_FILE`（不洩漏 POI 英文例外細節）。
   - **SIT2-002**：於 `mapRawStatus` 將 `已完成(鑑賞期內)` 映射為 `COMPLETED`；維持空白 `退貨數量` 視為 `0`、不誤建銷退單；若有效匯入訂單為 `已完成(鑑賞期內)` 或 `return_shipping_fee > 0` 且所有明細 `returned_quantity` 加總為 `0`，則加入 `manualReviewOrders` 提醒清單。
4. [ShopeeImportSummaryResponse.java](file:///c:/projects/apparel_erp/backend/src/main/java/com/apparel/erp/sales/dto/ShopeeImportSummaryResponse.java)
   - 新增向下相容欄位 `List<ManualReviewOrder> manualReviewOrders`（含 `platformOrderNo`、`reason`）及既有 6 參數建構子。
5. [ParsedShopeeImportBatch.java](file:///c:/projects/apparel_erp/backend/src/main/java/com/apparel/erp/sales/service/ParsedShopeeImportBatch.java) & [ShopeeImportPhase2Executor.java](file:///c:/projects/apparel_erp/backend/src/main/java/com/apparel/erp/sales/service/ShopeeImportPhase2Executor.java)
   - 於 Phase 1 至 Phase 2 批次傳遞 `manualReviewOrders`，匯入成功時隨 `ShopeeImportSummaryResponse` 一併回傳（未更動任何鎖定或帳務公式）。
6. [Phase3SalesDashboardIntegrationTest.java](file:///c:/projects/apparel_erp/backend/src/test/java/com/apparel/erp/Phase3SalesDashboardIntegrationTest.java)
   - 新增記憶體程式化加密 `.xlsx` 工具（無實體檔殘留）與 2 支整合測試：
     - `testEncryptedExcelPasswordProtection`：實測加密檔無密碼（`400 EXCEL_PASSWORD_REQUIRED`）、錯密碼（`400 EXCEL_PASSWORD_INCORRECT`）、正確密碼（`200` 成功匯入扣庫）及損毀檔（`400 INVALID_EXCEL_FILE` 無 POI 英文訊息）。
     - `testCompletedInReviewStatusAndManualReviewReminder`：實測 `已完成(鑑賞期內)` 附 `退貨運費 = 60.00` 且 `退貨數量` 空白之訂單成功匯入為 `COMPLETED`、不誤建銷退單、回傳 `manualReviewOrders` 提醒，且後續以 `已完成` 重匯維持 `COMPLETED -> COMPLETED` 冪等。

### B. 前端（`frontend/`）
7. [sales.ts](file:///c:/projects/apparel_erp/frontend/types/sales.ts)
   - 新增 `ManualReviewOrderReminder` 介面並擴充 `ShopeeImportSummaryResponse.manualReviewOrders?`。
8. [OrderImportWizard.vue](file:///c:/projects/apparel_erp/frontend/components/sales/OrderImportWizard.vue)
   - **SIT2-001**：新增純記憶體 `ref` 之「報表密碼（選填）」`<v-text-field>`（`type="password"` 附顯示/隱藏切換、`autocomplete="off"`、`clearable`，不寫入任何持久化儲存）；非空時隨 `FormData` 送出 `password`，未綁定補綁後「重新匯入原檔案」沿用同一 `File` 與 `password`，更換或清空檔案時同步清空密碼；收到 `EXCEL_PASSWORD_REQUIRED` 或 `EXCEL_PASSWORD_INCORRECT` 時顯示錯誤提示並自動聚焦密碼欄。
   - **SIT2-002**：匯入成功摘要下方新增「需人工核對退貨狀況」提醒區塊，條列 `manualReviewOrders` 之通路訂單編號與原因。
   - **SIT2-005**：未綁定清單表格之操作欄加上 `text-no-wrap pr-4` 與 `min-width: 84px`，狀態與通路商品編碼欄加上 `text-no-wrap`。
9. [index.vue](file:///c:/projects/apparel_erp/frontend/pages/index.vue)
   - **SIT2-004**：將「待確認匯款」與本月「營收」改為 `formatCurrency(..., 2)`，與毛利及 `DECIMAL(18, 2)` 一致。
10. [expenses.vue](file:///c:/projects/apparel_erp/frontend/pages/purchasing/expenses.vue)
    - **SIT2-005**：為營業費用（費用單號、費用類型、關聯進貨單、金額、發生日期、建立人）及成本價差表頭與欄位加上 `text-no-wrap`。

### C. 專案資安與版控衛生（根目錄）
11. [.gitignore](file:///c:/projects/apparel_erp/.gitignore)
    - **SIT2-003**：保留 `*.env`、`scripts/backend.env`、`!*.env.example`，補齊 `docs/shopee/`、`*.xlsx`、`*.xls`、`*.bak`、`*.7z`、`rclone.conf`、`backend/target/`、`frontend/node_modules/`、`frontend/.nuxt/`、`frontend/.output/`、`frontend/dist/`、`.DS_Store`、`Thumbs.db`。

---

## 三、自動化驗證結果

| 驗證項目 | 執行目錄與指令 | 結果 | 詳細數據 |
| :--- | :--- | :---: | :--- |
| **後端整合與單元測試** | `backend/`：`mvn test` | **PASS** | `BUILD SUCCESS`；`Tests run: 45, Failures: 0, Errors: 0, Skipped: 0`（含新增之 `testEncryptedExcelPasswordProtection` 與 `testCompletedInReviewStatusAndManualReviewReminder`） |
| **前端型別檢查** | `frontend/`：`npx nuxi typecheck` | **PASS** | Exit Code `0`（零型別錯誤） |
| **前端正式靜態建置** | `frontend/`：`npm run generate` | **PASS** | Exit Code `0`；Prerendered 18 routes |
| **靜態建置 `apiBase` 檢查** | `frontend/.output/public/200.html` | **PASS** | `window.__NUXT__.config={public:{apiBase:""},...}`，確認 `apiBase` 為 `""` |

---

## 四、針對性實證結果

### 4.1 加密真實報表未帶密碼呼叫 `POST /api/v1/shopee/import`
- **測試檔案**：`docs/shopee/Order.all.20261201_20261203.xlsx`（未提供 `password`）
- **測試環境**：以 `ApparelERP_Test` 測試設定暫時啟動 `apparel-erp-1.0.0.jar`（`127.0.0.1:8081`、`-Duser.timezone=UTC`），測畢已關閉程序並刪除暫存日誌。
- **實際 HTTP Status**：`400`
- **實際 JSON 回應**（無任何 POI 英文堆疊或內部技術訊息洩漏）：
```json
{"success":false,"error":{"code":"EXCEL_PASSWORD_REQUIRED","message":"此報表檔案已加密，請輸入報表密碼後重新上傳","details":null},"timestamp":"2026-12-17T07:29:01.6627787Z"}
```

### 4.2 更新後之 `.gitignore` 完整內容
```gitignore
# Environment secrets
*.env
scripts/backend.env
!*.env.example

# Sensitive reports & personal data
docs/shopee/
*.xlsx
*.xls

# Backups & credentials
*.bak
*.7z
rclone.conf

# Backend build artifacts
backend/target/

# Frontend dependencies & build outputs
frontend/node_modules/
frontend/.nuxt/
frontend/.output/
frontend/dist/

# OS metadata
.DS_Store
Thumbs.db
```

---

## 五、待人工確認項目

1. **2023～2026 年真實加密報表密碼實測**：由操作員於本機 `/sales/import` 頁面選擇 `docs/shopee/` 內 2023～2026 年受保護報表並輸入真實報表密碼進行預檢與匯入，確認近年報表欄位標題是否與系統預設 19 筆 `excel_column_mappings` 完全相容（密碼僅於記憶體解密，不會留存於系統或日誌）。
2. **`1024px` 窄視窗視覺抽檢**：操作員可於 `1024px` 寬度檢視 `/sales/import` 未綁定表格操作欄與 `/purchasing/expenses` 列表單行水平捲動視覺效果，以及首頁 `/` 儀表板三項金額 KPI 皆統一為兩位小數。
