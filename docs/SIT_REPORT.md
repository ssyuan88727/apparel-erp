## 一、Round 2 環境與資安檢查摘要

| 項目 | 實測配置與檢查結果 |
| :--- | :--- |
| **後端 URL** | `http://127.0.0.1:8081`（原預設埠 `8080` 仍被本機無關 `python` 程序 PID `8784` 佔用，故依任務指引以 `SERVER_PORT=8081`、`-Duser.timezone=UTC` 啟動；正式範本 [nginx.conf.template](file:///c:/projects/apparel_erp/scripts/nginx.conf.template#L35) 與 [backend.env.example](file:///c:/projects/apparel_erp/scripts/backend.env.example#L9) 均已統一對齊 `8080`） |
| **前端 URL** | `http://127.0.0.1:3000`（Nuxt 3.21.11 Dev Server，以環境變數 `NUXT_DEV_API_PROXY=http://127.0.0.1:8081` 啟動；另靜態建置產物 [frontend/.output/public/200.html](file:///c:/projects/apparel_erp/frontend/.output/public/200.html#L28) 已驗證為乾淨正式建置） |
| **連線資料庫** | SQL Server 16.0（`127.0.0.1:1433`），強制隔離連線至 **`ApparelERP_Test`**；`dbo.flyway_schema_history` 之 `V1`、`V2`、`V3` 皆為 `success = 1`；`dbo.excel_column_mappings` 維持預設 19 筆未更動 |
| **Git 與 `.gitignore` 檢查** | 專案根目錄執行 `git status` 回報 `fatal: not a git repository`（尚未初始化 Git 倉庫）。[`.gitignore`](file:///c:/projects/apparel_erp/.gitignore#L1-L3) 目前僅含 3 行（`*.env`、`scripts/backend.env`、`!*.env.example`），**尚未忽略 `docs/shopee/` 或 `*.xlsx`**，存在未來納入版控時洩漏買家個資風險（見 **SIT2-003**） |
| **環境清理確認** | 本輪啟動之後端（8081）與前端（3000）暫時性程序皆已於測試完成後終止；專案目錄與 `docs/shopee/` 無任何殘留測試檔 |

---

## 二、Round 1 修復項目回歸結果表

| 編號 | 回歸項目 | 狀態 | 實證結果與依據 |
| :--- | :--- | :---: | :--- |
| **SIT-001** | `apiBase`、建置產物與開發期 Proxy | **PASS** | 1. [frontend/.output/public/200.html](file:///c:/projects/apparel_erp/frontend/.output/public/200.html#L4-L28) 確認 `window.__NUXT__.config.public.apiBase === ""`，全數引用正式雜湊檔（`/_nuxt/BUnpEf4C.js`、`/_nuxt/entry.CsE_FPLl.css`），無 `/_nuxt/@vite/client` 或本機路徑殘留。<br>2. [frontend/nuxt.config.ts](file:///c:/projects/apparel_erp/frontend/nuxt.config.ts#L1-L3) 支援 `NUXT_PUBLIC_API_BASE` 與 `NUXT_DEV_API_PROXY`；實測透過 `http://127.0.0.1:3000/api/v1/auth/login`（`200`）與 `http://127.0.0.1:3000/uploads/products/...png`（`200`, `image/png`）轉發正常。<br>3. [frontend/utils/apiClient.ts](file:///c:/projects/apparel_erp/frontend/utils/apiClient.ts#L12-L25) 於非開發模式以正規表達式 `^https?:\/\/(127\.0\.0\.1|localhost)(:\d+)?(\/|$)` 將本機位址統一降級為 `""`。 |
| **SIT-002** | HTTP 405 / 404 與日誌衛生 | **PASS** | 1. 攜帶有效 Token 實測 `DELETE /api/v1/spus/1` → HTTP `405`、`code = "METHOD_NOT_ALLOWED"`、`message = "不支援的請求方法：DELETE"`。<br>2. 實測 `GET /api/v1/non-existent` → HTTP `404`、`code = "NOT_FOUND"`、`message = "找不到請求的資源"`。<br>3. 後端日誌僅記錄單行 `WARN c.a.e.c.e.GlobalExceptionHandler`（無 `ERROR` 堆疊）。 |
| **SIT-003** | 窄視窗（`1024px`）抽屜、側邊欄與表格防折行 | **PASS** *(附輕微 P2)* | 於真實瀏覽器設定視窗寬度 `1024x900` 實測：<br>1. `/sales/orders`（`720px` 抽屜）與 `/inventory`（`820px` 抽屜）開啟後均疊加於左側 `244px` 固定側邊欄之上，**零遮擋**，標題、關閉鈕與明細完整可見。<br>2. 展開側邊欄 4 大群組，所有 13 個子選單（含「訂單報表匯入」、「銷售訂單查詢」、「銷貨退回驗收」）皆完整顯示、**無 `…` 截斷**。<br>3. `/sales/returns`、`/purchasing/orders`、`/sales/orders` 皆維持單行（`36–41px` 列高）並於卡片內水平捲動無破版；`/purchasing/credits` 餘額卡 `NT$ 450.00` 單行不換行。（唯 `/purchasing/expenses` 與 `/sales/import` 未綁定表仍有輕微窄視窗細部排版可優化，見 **SIT2-005**。） |
| **SIT-004** | 首頁毛利 KPI 兩位小數顯示 | **PASS** *(附 P2)* | 瀏覽器實測首頁 `/`「本月已完成訂單」卡片實際顯示 **`NT$ 3,210.75 毛利`**，與 `GET /api/v1/dashboard/summary` 回傳 `monthlyGrossProfit: 3210.75` 完全一致（兩位小數）。唯同頁「營收」（`NT$ 4,740`）與「待確認匯款」（`NT$ 200`）仍預設取整數（見 **SIT2-004**）。 |
| **SIT-005** | 後端啟動日誌衛生 | **PASS** | 檢視本次 Spring Boot 完整啟動日誌，已完全移除 `Using generated security password` 警告與 `inMemoryUserDetailsManager` 訊息。 |
| **401 導轉** | 無效 Token 呼叫受保護頁面自動導回 `/login` | **NOT_TESTED** | 靜態確認 [frontend/utils/apiClient.ts](file:///c:/projects/apparel_erp/frontend/utils/apiClient.ts#L57-L114) 已改於 `await $fetch(...)` 前同步擷取 `useRouter()` 並備妥 `navigateTo('/login', { replace: true })`；但因瀏覽器測試沙盒限制 `page.evaluate()` 及 `localStorage`/Cookie 直接寫入，無法於瀏覽器端人工注入無效 Token 觸發 401 實測（未登入直訪 `/` 自動導回 `/login` 已於瀏覽器實測 `PASS`）。 |

---

## 三、`docs/shopee/` 真實訂單 `.xlsx` 測試報告

### 3.1 檔案盤點與結構摘要（唯讀掃描全部 60 份，去識別化）

| 盤點維度 | 實測統計結果 |
| :--- | :--- |
| **檔案總數與期間** | 共 **60** 份（`Order.all.20220101_20220131.xlsx` ～ `Order.all.20261201_20261203.xlsx`） |
| **檔案格式分布** | - **未加密標準 OOXML（`.xlsx`）**：**11 份**（`2022/01`～`2022/08`、`2022/10`～`2022/12`）<br>- **受密碼加密之 OLE2 容器 `.xlsx`**：**49 份**（`2022/09` 以及 `2023/01`～`2026/12` 全數月份；Apache POI `WorkbookFactory.create` 全數拋出 `EncryptedDocumentException: The supplied spreadsheet is protected, but no password was supplied`） |
| **可讀 11 份基本統計** | 工作表名稱皆為 `orders`（單工作表）；欄位數皆為 **57 欄**（標題結構完全一致，僅 1 種變體）；資料總列數 **279 列**（其中 `2022/01` 與 `2022/05` 為 0 資料列空報表）、獨立訂單數 **227 筆** |
| **訂單狀態字串全集（11 份）** | `已完成`：**245 列**、`不成立`：**30 列**、**`已完成(鑑賞期內)`：4 列**（分布於 `202208`、`202210`、`202212` 共 3 份檔案；該 4 列之 `退貨 / 退款狀態` 均為 `已同意申請`、`退貨運費 = 60.00`，但 `退貨數量` 欄位皆為空白） |
| **日期格式樣本** | 皆為文字型態（`STRING`），格式 `yyyy-MM-dd HH:mm`（台灣時間，例如 `2022-02-15 22:12`、`2022-04-04 14:02`） |
| **數值／費用型態** | 全部金額與數量欄皆存為文字型態（`STRING`），無千分位逗號、無負號；`退貨數量` 279 列全為空白儲存格（`<empty>`） |
| **特殊結構檢查** | 合併儲存格：`0`、隱藏列：`0`、空白列：`0`、空 `商品ID`：`0`、空 `規格ID`：`0`；同訂單重複相同 `商品ID_規格ID`：**1 筆訂單**（於 `Order.all.20220801_20220831.xlsx`，同一編碼以不同活動單價 `484.00` 與 `499.00` 分列）；最大商品名稱長度：**58 字元**（遠小於 `NVARCHAR(500)`）；含 Emoji 商品名稱：**135 列**；含換行字元商品名稱：**1 列** |

### 3.2 系統預設 19 筆欄位對照（`dbo.excel_column_mappings`）比對結果

| 比對結果 | 說明 |
| :--- | :--- |
| **19 / 19 完全相符（無差異）** | 11 份未加密真實蝦皮報表的 57 個欄位標題中，系統預設之 18 個必填欄位與 1 個選填欄位（`訂單成立日期`）**全數精確命中**，直接以預設設定上傳未發生任何 `MISSING_EXCEL_COLUMNS` 錯誤，無須調整預設種子標題。（註：49 份 2023～2026 加密報表因無密碼無法讀取標頭，標註為 `NOT_TESTED`。） |

### 3.3 兩階段匯入、瀏覽器精靈與冪等性實測結果

| 測項 | 使用真實檔案 | 執行介面 | 實測結果 | 狀態 |
| :--- | :--- | :---: | :--- | :---: |
| **加密報表上傳** | `Order.all.20261201_20261203.xlsx` | API | 回傳 HTTP `400 INVALID_EXCEL_FILE`，但錯誤訊息洩漏 POI 內部英文（`"eg HSSF instead of XSSF"`），無法辨識加密狀態（見 **SIT2-001**）；DB 零寫入 | **FAIL** |
| **空資料報表上傳** | `Order.all.20220101_20220131.xlsx`（0 列） | API | 回傳 HTTP `200`，`totalProcessedOrders: 0`，DB 零寫入 | **PASS** |
| **Phase 1 未知狀態阻斷** | `Order.all.20221001_20221031.xlsx` | API | 回傳 HTTP `422 SHOPEE_IMPORT_VALIDATION_FAILED`（`phase: "PHASE_1_UNKNOWN_STATUS"`），精確列出 `rawStatus: "已完成(鑑賞期內)"`，DB 零寫入（防呆正常，但暴露實務相容缺口，見 **SIT2-002**） | **PASS** *(防呆)* / **FAIL** *(相容性)* |
| **Phase 1 未綁定阻斷** | `Order.all.20221101_20221130.xlsx` | API | 回傳 HTTP `422`（`phase: "PHASE_1_UNBOUND_SKU"`），完整列出全部 19 個未綁定 `商品ID_規格ID`，DB 零寫入 | **PASS** |
| **Phase 2 缺貨整批 Rollback** | `Order.all.20221101_20221130.xlsx` | API | 建立 19 個 `SIT2-` SKU 與映射，刻意留 `SIT2-NOV-SKU-001` 庫存為 `0`；回傳 HTTP `422`（`phase: "PHASE_2_INSUFFICIENT_STOCK"`），完整彙整全部 6 筆受影響缺貨訂單，DB `sales_orders` 與其餘 18 個 SKU 庫存（`on_hand=50`）100% Rollback | **PASS** |
| **補齊庫存正式匯入** | `Order.all.20221101_20221130.xlsx` | API | 盤盈補齊至 50（單位成本 `100.0000`）後匯入成功：HTTP `200`，`totalProcessedOrders: 30, createdOrders: 30, updatedOrders: 0, skippedOrders: 0, ignoredUnpaidOrders: 0, salesReturnsCreated: 0` | **PASS** |
| **重複匯入冪等性** | `Order.all.20221101_20221130.xlsx`（第 2 次） | API | 回傳 HTTP `200`，`createdOrders: 0, updatedOrders: 0, skippedOrders: 30, salesReturnsCreated: 0`；SQL 核對 19 個 SKU 庫存與 `inventory_ledger` 總筆數（`71`）完全無異動 | **PASS** |
| **瀏覽器 `/sales/import` 精靈全流程** | `Order.all.20220701_20220731.xlsx`（6 單 / 7 列） | 真實瀏覽器 UI | Tab 2 上傳原檔 → 畫面顯示 `422 PHASE_1_UNBOUND_SKU` 警示與 1 筆未綁定列（`21516891441_190925787636`，進度 `0/1`）→ 點擊「立即綁定」選取 `SIT2-JUL-SKU-006` 儲存（`201`，進度變綠 `1/1`）→ 免重選檔直接點擊「重新匯入原檔案」→ 回傳 `200` 顯示「訂單報表匯入成功」（處理 `6`、新增 `6`、略過 `0`），0 Console Error、無重複 Toast | **PASS** |

### 3.4 Python 獨立重算 vs SQL Server 交叉核對結果

| 真實報表檔案 | 驗證訂單數 | 狀態分布 | 項目 | Python 獨立重算預期 | SQL Server 實查值 | 差異筆數 |
| :--- | :---: | :---: | :--- | :---: | :---: | :---: |
| **`Order.all.20221101_20221130.xlsx`** | 30 / 30 | `COMPLETED`: 27<br>`CANCELLED`: 3 | 已完成營收加總（`product_total_amount`）<br>平台費用合計（6 項 `abs()`，不含買家運費）<br>銷貨成本合計（`total_cogs`）<br>鎖定毛利合計（`gross_profit`）<br>逐筆 12 欄比對（含 `completed_at` UTC-8h）<br>19 個 SKU 期末 `on_hand` / `reserved` / `avg_unit_cost` | `17,169.00`<br>`1,710.00`<br>`3,300.00`<br>`12,159.00`<br>30 筆 × 12 欄<br>19 個 SKU | `17,169.00`<br>`1,710.00`<br>`3,300.00`<br>`12,159.00`<br>全數吻合<br>全數吻合 | **0**<br>**0**<br>**0**<br>**0**<br>**0**<br>**0** |
| **`Order.all.20220701_20220731.xlsx`** *(瀏覽器匯入)* | 6 / 6 | `COMPLETED`: 5<br>`CANCELLED`: 1 | 已完成營收加總（`product_total_amount`）<br>平台費用合計（6 項 `abs()`，不含買家運費）<br>銷貨成本合計（`total_cogs`）<br>鎖定毛利合計（`gross_profit`）<br>逐筆 12 欄比對（含 `completed_at` UTC-8h） | `1,538.00`<br>`127.00`<br>`600.00`<br>`811.00`<br>6 筆 × 12 欄 | `1,538.00`<br>`127.00`<br>`600.00`<br>`811.00`<br>全數吻合 | **0**<br>**0**<br>**0**<br>**0**<br>**0** |

> 確認結果：兩份真實報表共 36 筆訂單、44 列明細（含大量 Emoji 商品名、字串型態數值、空白退貨數、台灣時間轉 UTC）均**無欄位截斷、無金額精度尾差、無日期解析失敗、無誤建銷退單**（`sales_returns` 維持 2 筆，0 筆誤建）。

---

## 四、Round 2 新發現問題清單（依嚴重度排序）

> **P0 級問題**：**0 筆**。

### [P1] SIT2-001：真實蝦皮 2023～2026 報表（49 / 60 份）為受密碼保護之加密 `.xlsx`，後端無法辨識並回傳誤導性 POI 英文錯誤

- **影響模組／路由／API**：[ShopeeExcelParser.java](file:///c:/projects/apparel_erp/backend/src/main/java/com/apparel/erp/sales/service/ShopeeExcelParser.java#L112-L142)、`POST /api/v1/shopee/import`、`/sales/import`
- **重現步驟**：
  1. 透過 `POST /api/v1/shopee/import` 上傳 `docs/shopee/Order.all.20261201_20261203.xlsx`（或 2022/09 及 2023/01～2026/12 任一真實檔案）。
- **預期結果（對照 SPEC 3.4 / ARCHITECTURE 3.3.3）**：
  - 系統應能正確辨識受密碼保護之蝦皮個資加密 `.xlsx`（如透過 `WorkbookFactory.create(stream, password)` 支援選填密碼輸入，或攔截 `EncryptedDocumentException` 回傳明確中文錯誤碼與操作指引，提示使用者輸入匯出密碼或先解除保護另存）。
- **實際結果與證據**：
  - HTTP Status：`400 Bad Request`
  - Response Body：
    ```json
    {"success":false,"error":{"code":"INVALID_EXCEL_FILE","message":"無法讀取上傳的 .xlsx 檔案，請確認檔案格式正確：The supplied data appears to be in the OLE2 Format. You are calling the part of POI that deals with OOXML (Office Open XML) Documents. You need to call a different part of POI to process this data (eg HSSF instead of XSSF)","details":null}}
    ```
  - 原因：受密碼保護的 OOXML `.xlsx` 在檔案底層採 OLE2 容器封裝（`EncryptionInfo` + `EncryptedPackage`），但 `ShopeeExcelParser.java:112` 直接呼叫 `new XSSFWorkbook(excelStream)`，導致拋出誤導性 `OLE2OfficeXmlFileException` 英文訊息，且 49 / 60 份近四年真實月報均無法直接匯入。

### [P1] SIT2-002：真實蝦皮報表含未納管狀態 `已完成(鑑賞期內)` 阻斷整批匯入，且該類「已同意退貨」訂單之 `退貨數量` 欄為空白

- **影響模組／路由／API**：[ShopeeExcelParser.java](file:///c:/projects/apparel_erp/backend/src/main/java/com/apparel/erp/sales/service/ShopeeExcelParser.java#L56-L60) & [mapRawStatus](file:///c:/projects/apparel_erp/backend/src/main/java/com/apparel/erp/sales/service/ShopeeExcelParser.java#L645-L657)、`POST /api/v1/shopee/import`
- **重現步驟**：
  1. 上傳 `docs/shopee/Order.all.20221001_20221031.xlsx`（另 `202208`、`202212` 亦含相同狀態）。
- **預期結果（對照 SPEC 3.4.3～3.4.4）**：
  - 實務蝦皮台灣賣家中心常見之正式狀態應能明確納管處理，避免合法歷史月報整份無法匯入；且針對已同意退貨退款之訂單應確保能正確觸發銷退驗收流程。
- **實際結果與證據**：
  - HTTP Status：`422 Unprocessable Entity`（`phase: "PHASE_1_UNKNOWN_STATUS"`，清單回報 `rawStatus: "已完成(鑑賞期內)"`），導致 `202208`、`202210`、`202212` 三份真實報表皆無法匯入。
  - 實地檢視 4 筆 `已完成(鑑賞期內)` 列之非個資欄位發現：4 筆皆具 `退貨 / 退款狀態 = 已同意申請`、`訂單完成時間` 非空、`退貨運費 = 60.00`，但**`退貨數量` 欄皆為空白 `""`**。建議產品規格明確定義 `已完成(鑑賞期內)` 之狀態機歸屬，並評估如何處理「已同意退貨但蝦皮未填 `退貨數量`」之銷退單產生機制。

### [P1] SIT2-003：`.gitignore` 未忽略含真實買家個資之 `docs/shopee/` 目錄

- **影響模組／路由／API**：[`.gitignore`](file:///c:/projects/apparel_erp/.gitignore#L1-L3)、`docs/shopee/`（60 份真實蝦皮報表）
- **重現步驟**：
  1. 讀取根目錄 `.gitignore` 並確認 `docs/shopee/` 內含 60 份含真實買家姓名、電話、地址、買家帳號之 `.xlsx` 檔案。
- **預期結果（資安與個資保護規範）**：
  - `.gitignore` 應明確加入 `docs/shopee/`（及建議排除測試用 `*.xlsx`），防止專案初始化 Git 或推送遠端倉庫時不慎將 60 份真實客戶個資外洩。
- **實際結果與證據**：
  - `.gitignore` 全文僅 3 行（`*.env`、`scripts/backend.env`、`!*.env.example`），完全未排除 `docs/shopee/`。

### [P2] SIT2-004：首頁儀表板「營收」與「待確認匯款」KPI 仍採整數四捨五入，與毛利兩位小數顯示不一致

- **影響模組／路由／API**：[frontend/pages/index.vue](file:///c:/projects/apparel_erp/frontend/pages/index.vue#L104-L127)
- **重現步驟**：
  1. 登入後檢視首頁 `/` 4 張 KPI 卡片。
- **預期結果**：
  - 金額 KPI 宜統一顯示至小數點後兩位（或統一格式規範），與資料庫 `DECIMAL(18, 2)` 精度一致。
- **實際結果與證據**：
  - 瀏覽器實測：「本月已完成訂單」之毛利已修正為 `NT$ 3,210.75`，但同卡片下方營收顯示 `營收 NT$ 4,740`、「待確認匯款」顯示 `NT$ 200`（未傳入 `digits = 2`）。

### [P2] SIT2-005：窄視窗（`1024px`）下 `/sales/import` 未綁定清單與 `/purchasing/expenses` 仍有輕微排版緊湊

- **影響模組／路由／API**：`/sales/import`、`/purchasing/expenses`
- **重現步驟**：
  1. 於 `1024x900` 視窗操作 `/sales/import` 觸發未綁定清單與瀏覽 `/purchasing/expenses`。
- **預期結果**：
  - 操作按鈕欄位保持充足留白不貼邊、費用清單欄位維持與其他列表頁一致的 `nowrap` 水平捲動體驗。
- **實際結果與證據**：
  - 瀏覽器實測於 `1024px` 下，`/sales/import` 未綁定表格最右側操作欄貼近捲動邊緣，`/purchasing/expenses` 仍有少量欄位折行（不影響操作功能）。

---

## 五、Round 2 `NOT_TESTED` 項目清單與原因

1. **瀏覽器端人工竄改 `localStorage` 觸發 401 自動導回 `/login`**：
   - **原因**：`webview_browser` 沙盒環境禁止執行 `page.evaluate()` 及直接修改 `localStorage` / Cookies，無法於瀏覽器內人工植入無效 JWT；本輪已透過靜態檢視確認 [apiClient.ts](file:///c:/projects/apparel_erp/frontend/utils/apiClient.ts#L57-L114) 改於 `await` 前取得 `router` 並附 `navigateTo` 備援，且 API 層無效 Token 401 與未登入造訪 `/` 導回 `/login` 皆已實測 `PASS`。
2. **49 份受密碼保護之 2022/09 及 2023～2026 蝦皮 `.xlsx` 內部欄位標題與帳務內容核對**：
   - **原因**：該 49 份檔案皆為受密碼加密之 Excel 檔案（無解密密碼），無法直接開啟讀取其標題列或資料列；建議於後續提供解密後測試檔或實作 `SIT2-001` 密碼解密功能後補測近年（2023～2026）蝦皮欄位標題是否有變動。


---

# 第三輪 SIT 回歸測試報告（Round 3）

- **測試日期**：2026-12-17
- **測試依據**：[docs/FIX_REPORT.md](file:///c:/projects/apparel_erp/docs/FIX_REPORT.md)（針對 `SIT2-001`～`SIT2-005` 修復回歸 + 基礎冒煙確認）
- **紅線與資安遵守確認**：全程未修改 `backend/`、`frontend/`、`scripts/`、`.gitignore`、`pom.xml`、`package.json` 或任何資料庫 Schema／Migration；`docs/shopee/` 下 60 份原檔保持唯讀；所有新增測試主檔隔離於 `ApparelERP_Test` 並以 `SIT3-` 命名；測試全程僅使用空密碼與假錯誤密碼 `SIT3-DUMMY-WRONG-PW`，嚴禁使用或記錄任何真實報表密碼與買家個資。

---

## 一、Round 3 環境與清理確認

| 項目 | 實測配置與清理結果 |
| :--- | :--- |
| **後端 URL** | `http://127.0.0.1:8081`（因 `8080` 仍遭本機無關 `python` PID `8784` 佔用，以 `Start-Process` 啟動已編譯 Fat JAR `backend/target/apparel-erp-1.0.0.jar`，鎖定 `"-Duser.timezone=UTC"` 與 `"-Dserver.port=8081"`，日誌導向 `%TEMP%\sit3_backend_*.log`） |
| **前端 URL** | `http://127.0.0.1:3000`（`Start-Process` 搭配 `NUXT_DEV_API_PROXY=http://127.0.0.1:8081` 啟動 Nuxt Dev Server，日誌導向 `%TEMP%\sit3_frontend_*.log`） |
| **連線資料庫** | Microsoft SQL Server 16.0（`127.0.0.1:1433`），強制隔離連線至 **`ApparelERP_Test`**（`V1`～`V3` 皆為 `success = 1`；正式庫 `ApparelERP` 零觸碰） |
| **基礎冒煙檢查** | 1. 後端啟動與全程日誌：**無** `Using generated security password`、**無** `inMemoryUserDetailsManager`。<br>2. 靜態建置 [frontend/.output/public/200.html](file:///c:/projects/apparel_erp/frontend/.output/public/200.html#L28)：`window.__NUXT__.config.public.apiBase === ""`（**PASS**）。 |
| **環境與暫存檔清理** | 測畢已強制關閉本次啟動之後端（`8081`）與前端（`3000`）程序樹並以 `netstat -ano` 確認 `8081`／`3000` 均無監聽、無殘留 `apparel-erp-1.0.0.jar` 程序；已刪除所有 Round 3 暫存腳本（含 `sit3_api_prep.py`、`sit3_verify_oct.py`、`sit3_state.json`）與 `%TEMP%\sit3_*` 暫存日誌及假 `.xlsx` 檔。 |

---

## 二、`SIT2-001`～`SIT2-005` 回歸結果總表

| 編號 | 回歸項目 | 最終狀態 | 關鍵實測證據（API / SQL / 瀏覽器） |
| :--- | :--- | :---: | :--- |
| **SIT2-001** | 加密 `.xlsx` 阻斷、錯誤訊息與密碼衛生 | **PASS** *(真實密碼解密見 `NOT_TESTED`)* | **API 實測**：<br>1. `Order.all.20261201_20261203.xlsx` 不帶密碼 → HTTP `400`、`code = "EXCEL_PASSWORD_REQUIRED"`、`message = "此報表檔案已加密，請輸入報表密碼後重新上傳"`（零 POI 英文訊息）。<br>2. 帶假錯密碼 `SIT3-DUMMY-WRONG-PW` → HTTP `400`、`code = "EXCEL_PASSWORD_INCORRECT"`、`message = "報表密碼錯誤，請確認密碼後重試"`（回應未回顯密碼）。<br>3. `%TEMP%\sit3_fake_corrupt.xlsx` 假損毀檔 → HTTP `400`、`code = "INVALID_EXCEL_FILE"`、`message = "無法讀取上傳的 .xlsx 檔案，請確認檔案格式正確"`（零 POI 英文例外）。<br>**日誌與前端密碼衛生**：後端 stdout/stderr 日誌零殘留 `SIT3-DUMMY-WRONG-PW`；靜態檢視確認 [OrderImportWizard.vue](file:///c:/projects/apparel_erp/frontend/components/sales/OrderImportWizard.vue#L644) 密碼僅存記憶體 `ref`，全站無任何寫入 `localStorage`/`sessionStorage`/Pinia 程式碼。<br>**瀏覽器 `/sales/import` UI 實測**：確認 `type="password"`、`autocomplete="off"`、顯示/隱藏眼型切換與 `clearable` 正常；無密碼送出加密檔顯示 `此報表檔案已加密，請輸入報表密碼後重新上傳` 且焦點自動移至密碼欄（`[active]`）；填入假密碼重送顯示 `報表密碼錯誤，請確認密碼後重試`；更換檔案後密碼欄自動清空為 `""`。 |
| **SIT2-002** | `已完成(鑑賞期內)` 納管、`manualReviewOrders` 提醒與冪等性 | **PASS** | **3 份歷史實檔 Phase 1 預檢**：`202208`（21 未綁定）、`202210`（8 未綁定）、`202212`（22 未綁定）皆不再回傳 `PHASE_1_UNKNOWN_STATUS`（`unknownStatuses = 0`），直接進入 `422 PHASE_1_UNBOUND_SKU` 且 DB 零寫入。<br>**`Order.all.20221001_20221031.xlsx` 瀏覽器端對端匯入**：補建 `SIT3-SPU-OCT22`（8 SKU、映射與各 50 庫存 @ `100.0000`）後於 `/sales/import` 上傳成功（HTTP `200`：處理 `15`、新增 `15`、更新 `0`、略過 `0`、未付款 `0`、銷退單 `0`），畫面正確呈現黃色警示卡 **`需人工核對退貨狀況（1 筆）`**，條列 `221018N0NG63V9` 及原因「狀態為「已完成(鑑賞期內)」且含退貨運費，但退貨數量為 0，請人工核對退貨」。<br>**SQL Server 交叉核對**：15 單（`COMPLETED` 12、`CANCELLED` 3）12 欄比對 **0 差異**（已完成營收 `5,837.00`、費用 `596.00`、COGS `1,300.00`、毛利 `3,941.00`）；原鑑賞期訂單 `221018N0NG63V9` 入庫為 `status = 'COMPLETED'`、`completed_at = 2022-11-16 17:03:00.000`（UTC）、`return_shipping_fee = 60.00`、`total_cogs = 100.00`、`gross_profit = 430.00`；`dbo.sales_returns` 維持 2 筆未誤建。<br>**重複匯入冪等性**：原檔第 2 次重匯回傳 HTTP `200`（`createdOrders = 0, updatedOrders = 0, skippedOrders = 15, salesReturnsCreated = 0`），`sku_inventories` 與 `inventory_ledger`（`104` 筆）完全無異動。 |
| **SIT2-003** | `.gitignore` 資安規則覆核 | **PASS** | 檢視根目錄 [`.gitignore`](file:///c:/projects/apparel_erp/.gitignore#L1-L27)（27 行），確認完整涵蓋全部 16 項規則：`*.env`、`scripts/backend.env`、`!*.env.example`、`docs/shopee/`、`*.xlsx`、`*.xls`、`*.bak`、`*.7z`、`rclone.conf`、`backend/target/`、`frontend/node_modules/`、`frontend/.nuxt/`、`frontend/.output/`、`frontend/dist/`、`.DS_Store`、`Thumbs.db`。目前專案仍未初始化 Git（`fatal: not a git repository`），故 `git check-ignore` 為 `N/A`。 |
| **SIT2-004** | 首頁儀表板金額 KPI 兩位小數 | **PASS** | 真實瀏覽器開啟 `http://127.0.0.1:3000/` 實測三項金額 KPI 皆精確顯示兩位小數且與 `GET /api/v1/dashboard/summary` 一致：<br>- 待確認匯款：**`NT$ 200.00`**<br>- 本月營收：**`NT$ 4,740.00`**<br>- 本月毛利：**`NT$ 3,210.75`** |
| **SIT2-005** | 窄視窗（`1024x900`）排版驗證 | **PASS** | 真實瀏覽器於 `1024x900` 實測，0 Console Error、0 非預期網路錯誤：<br>1. `/sales/import` 上傳 `Order.all.20220801_20220831.xlsx` 顯示未綁定表（18 列）：`狀態` 與 `通路商品編碼` 皆具 `text-no-wrap` 維持單行；右側 `操作` 欄（`84px` 寬、`pr-4`）之「立即綁定」按鈕距右緣具 `16px` 留白不貼邊，整表於卡片內正常水平捲動無破版。<br>2. `/purchasing/expenses` 雙頁籤（「營業費用管理」與「成本價差稽核（唯讀）」）：單號、類型、關聯單據、金額、日期、建立人／操作人皆具 `text-no-wrap` 維持單行並於卡片內正常水平捲動無破版。 |

---

## 三、Round 3 新發現問題清單

- **P0**：**0 筆**
- **P1**：**0 筆**
- **P2**：**0 筆**（註：`/purchasing/expenses` 營業費用表的長文字 `備註` 欄刻意保留換行以防撐爆表格寬度，屬合理設計，不影響核心單號／金額／人員可讀性。）

---

## 四、Round 3 `NOT_TESTED` 項目清單與原因

1. **真實 2023～2026 加密 `.xlsx` 檔案使用「正確真實密碼」解密匯入與近年欄位標題核對**：
   - **原因**：依資安紅線，自動化測試過程不持有亦不記錄真實報表密碼，本輪僅以空密碼與假錯誤密碼實測阻斷流程（後端正確密碼解密能力已於 `Phase3SalesDashboardIntegrationTest#testEncryptedExcelPasswordProtection` 透過記憶體加密檔自動化驗證通過）；真實 2023～2026 加密報表之正確密碼解密匯入需由操作員於本機人工確認（若操作員已於本機自行驗證解密成功，可於上線紀錄備註「真實密碼解密匯入已由操作員本機人工確認」）。
2. **`git check-ignore -v docs/shopee/Order.all.20261201_20261203.xlsx` 實測**：
   - **原因**：專案根目錄目前尚未執行 `git init`（`fatal: not a git repository`）；`.gitignore` 規則本身已逐行覆核完全符合要求，待建立 Git 倉庫後即可自動生效。
