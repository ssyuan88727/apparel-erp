# 服飾零售業進銷存 ERP — AI Coding Agent 開發規範（CONVENTIONS.md）

* **適用範圍**：全專案後端（Spring Boot）、資料庫（SQL Server）與前端（Nuxt SPA）。
* **最高原則**：`docs/SPEC.md`（商業規格）與 `docs/ARCHITECTURE.md`（技術架構）為唯一事實來源；凡違反本文件之程式碼、依賴或 SQL，一律視為無效產出並必須重寫。
* **邊界紅線**：嚴禁引入微服務、Docker/WSL2 部署配置，亦嚴禁實作 `SPEC.md` 第 6 節排除項目（完整月度損益表、運費分攤至單品成本、私下換貨、多倉庫/POS、蝦皮 Open API）。

---

## 0. Monorepo 專案目錄結構（嚴格鎖定）

* **根目錄隔離鐵律**：全專案強制採用以下 Monorepo 目錄結構，**嚴禁**將 `pom.xml`、`package.json`、`nuxt.config.ts` 或任何前後端設定檔直接置於專案根目錄。

```text
apparel_erp/
├── CONVENTIONS.md          # AI Coding Agent 開發鐵律
├── HANDOFF.md              # 跨階段交接文件（Phase 1 結案起建立與維護）
├── docs/                   # SPEC.md、ARCHITECTURE.md
├── backend/                # Spring Boot + 純 MyBatis Maven 專案 (pom.xml, src/...)
├── frontend/               # Nuxt SPA + 純 Vuetify (Phase 4 建立)
└── scripts/                # Windows 部署與每日備份腳本 (Phase 5 建立)
```

---

## 1. 技術棧與依賴白名單（嚴格鎖死）

* **版本鎖定原則**：所有框架與套件一律採用「各核心依賴間官方正式相容之最新穩定版」，嚴禁引入 Snapshot、Milestone 或非白名單套件；若確有新增依賴需求，必須先停下並取得人類架構師明確核准。

### 1.1 後端 Maven 白名單（JDK 21+ / Spring Boot / 純 MyBatis）
* **Web / Security / Validation**：`spring-boot-starter-web`、`spring-boot-starter-validation`、`spring-boot-starter-security`
* **持久化與 Migration**：`org.mybatis.spring.boot:mybatis-spring-boot-starter`、`com.microsoft.sqlserver:mssql-jdbc`、`org.flywaydb:flyway-core`、`org.flywaydb:flyway-sqlserver`
* **JWT / Excel / OpenAPI**：`io.jsonwebtoken:jjwt-api`（含 `jjwt-impl`、`jjwt-jackson`）、`org.apache.poi:poi-ooxml`、`org.springdoc:springdoc-openapi-starter-webmvc-ui`
* **程式碼精簡**：`org.projectlombok:lombok`（**僅限** Domain Model 與 `@Slf4j`；**所有 Request / Response DTO 一律強制使用 Java `record`**）
* **測試**：`spring-boot-starter-test`、`org.mybatis.spring.boot:mybatis-spring-boot-starter-test`
* **後端黑名單（嚴禁引入）**：Spring Data JPA / Hibernate、MyBatis-Plus、`PageHelper`、Redis、任何 Message Queue（Kafka / RabbitMQ 等）、Hutool。

### 1.2 前端 Nuxt SPA 白名單（`ssr: false` / 純 Vuetify）
* **UI 與圖示**：`vuetify`、`vuetify-nuxt-module`、`@mdi/font`
* **狀態管理**：`@pinia/nuxt`、`pinia`
* **表單驗證**：`vee-validate`、`@vee-validate/zod`、`zod`
* **圖表**：`echarts`、`vue-echarts`
* **工具庫**：`@vueuse/core`、`dayjs`
* **前端黑名單（嚴禁引入）**：Element Plus、Tailwind CSS、`axios`（一律使用 Nuxt 內建 `$fetch` 封裝於 `utils/apiClient.ts`）、`moment`、`lodash`。

---

## 2. 後端與資料庫開發鐵律（Spring Boot + MyBatis + SQL Server）

* **精度與數值**：
  * 嚴禁在任何商業邏輯、DTO 或計算中使用 `double` / `float`。
  * 金額與成本一律使用 `BigDecimal` 並明確指定 `RoundingMode.HALF_UP`：單位成本固定 `scale = 4`（對應 `DECIMAL(18, 4)`），金額、費用與價差固定 `scale = 2`（對應 `DECIMAL(18, 2)`）。所有成本、毛利與價差計算必須收斂於無狀態之 `InventoryCostCalculator`。
* **時間與時區**：
  * 嚴禁呼叫無參數的 `LocalDateTime.now()`。
  * JVM 啟動參數與應用程式入口必須強制鎖定 `UTC`（`-Duser.timezone=UTC` 並於啟動入口執行 `TimeZone.setDefault(TimeZone.getTimeZone("UTC"))`）。
  * 資料庫 `DATETIME2(3)` 一律儲存 UTC（Java 層使用 `Instant` / `OffsetDateTime`，DB 預設 `SYSUTCDATETIME()`），並必須於 MyBatis 註冊自訂 `UtcInstantTypeHandler` 統一讀寫 `DATETIME2(3)`。
  * API 輸出入統一 ISO-8601 含時區偏移格式；解析蝦皮 Excel 時間欄位時強制以 `ZoneId.of("Asia/Taipei")` 轉換為 UTC；所有台灣歸屬日期查詢（如儀表板趨勢、月統計與日期篩選）必須於 Java 層以 `ZoneId.of("Asia/Taipei")` 換算為 UTC 開閉區間 `[startUtc, endUtc)` 傳入 SQL。
* **交易邊界與三層悲觀鎖順序**：
  * `@Transactional(rollbackFor = Exception.class)` **僅能標註於 `Service` 層**，嚴禁標註於 `Controller` 或 `Mapper`。
  * 凡涉及庫存或廠商儲值金異動，必須於單一交易內透過 MyBatis 原生 `WITH (UPDLOCK, ROWLOCK)` 上鎖，並嚴格遵守全域防死鎖加鎖順序：
    1. **① `suppliers`**（異動儲值金前必鎖廠商主檔列，嚴禁鎖定 `supplier_credit_ledger`）
    2. **② 單據主檔（`purchase_orders` / `purchase_payments` / `sales_returns`）**（檢查與推進狀態前必先鎖目標單據；若同交易同時鎖定 `purchase_orders` 與 `purchase_payments`，必先鎖 `purchase_orders` 再鎖 `purchase_payments`）
    3. **③ `sku_inventories`（輸入 `skuIds` 去重後依 `ORDER BY sku_id ASC` 批次鎖定）**
* **不可變動表與禁刪紅線**：
  * 嚴禁撰寫任何針對 `inventory_ledger` 或 `supplier_credit_ledger` 的 `UPDATE` 或 `DELETE` SQL 語句（絕對 Append-Only）。
  * 嚴禁對已過帳單據提供編輯接口；嚴禁對任何主檔執行硬刪除（一律以 `is_active = 0` 停用，所有外鍵強制 `ON DELETE NO ACTION`）。
* **Schema 與字元集唯一管道**：
  * 所有資料庫結構變更必須透過新增 Flyway 腳本 `backend/src/main/resources/db/migration/V{n}__{description}.sql` 執行（`baseline-on-migrate: false`），嚴禁手動修改 DB 結構。
  * 所有字串欄位一律使用 `NVARCHAR`，嚴禁使用 `VARCHAR`。
* **原生分頁與 API 契約**：
  * 列表查詢一律共用 `<sql>` 條件片段，以獨立 `COUNT(*)` 查詢搭配 SQL Server 原生 `ORDER BY ... OFFSET #{offset} ROWS FETCH NEXT #{size} ROWS ONLY`（必含確定性 Tie-breaker 如 `id DESC`），回傳標準 `PageResponse<T>`（1-based `page`，`size` 上限 `100`）。
  * Controller 僅負責 `@Valid` 驗證與回傳統一 `ApiResponse<T>`，錯誤統一由 `@RestControllerAdvice` 回傳 `ErrorResponse`。

---

## 3. 前端開發鐵律（Nuxt SPA + Vuetify）

* **純 Vuetify 風格與架構**：
  * `nuxt.config.ts` 強制設定 `ssr: false`；全站元件與版面間距一律使用 Vuetify 原生元件與 Utility Classes（如 `pa-4`、`ga-3`、`d-flex`），全域預設 `density: 'compact'` 與 `zhHant` 語系。
  * 所有後端分頁列表一律使用 `<v-data-table-server>` 對接 `PageResponse<T>`。
* **表單驗證與防連點**：
  * 所有表單驗證必須透過 `vee-validate` + `@vee-validate/zod` + `zod`，並集中定義於 `schemas/`。
  * 所有送出、過帳、作廢、核銷、驗收、匯入按鈕必須綁定 `useAsyncAction` 控管 `:loading` 與 `:disabled`；高風險寫入操作（進貨過帳、進貨作廢、蝦皮整批匯入）必須同步開啟全螢幕 `<v-overlay persistent>` 遮罩。
* **ECharts 按需引入**：
  * 首頁儀表板圖表必須於 `plugins/echarts.ts` 透過 `echarts/core` 僅註冊實際使用之 Renderer、Chart 與 Component，嚴禁 `import * as echarts from 'echarts'` 全量引入。
* **嚴格型別對齊**：
  * 所有 API 請求、回應與錯誤結構皆須在 `types/` 定義明確 TypeScript `interface`（與後端 Java `record` 1:1 對齊），**嚴禁使用 `any`**。
* **禁止暴露檔案／圖片儲存路徑**：
  * 凡涉及圖片、附件、報表等檔案類功能，前端介面嚴禁以純文字顯示伺服器儲存路徑、相對路徑（如 `/uploads/products/...`）、UUID 重命名後之檔名或本機磁碟路徑；圖片應以縮圖預覽呈現，檔案類元件僅允許顯示使用者選取之原始檔名或簡潔狀態（如「已上傳」）。

---

## 4. 測試與驗收紀律

* **核心計算單元測試（JUnit 5）**：
  * `InventoryCostCalculator` 必須具備完整 JUnit 5 單元測試，至少涵蓋：`on_hand == 0` 歸零重置、移動加權平均 4 位小數 `RoundingMode.HALF_UP` 進位、單筆毛利計算（明確排除 `buyer_shipping_fee` 並扣除 `seller_coin_cashback`）以及進貨退回/作廢價差計算。
* **SQL Server 真實整合測試（`@SpringBootTest`）**：
  * 因純 MyBatis 無啟動期 Schema 校驗，凡涉及寫入或 `WITH (UPDLOCK, ROWLOCK)` 之 Mapper 與 Service，**必須**具備連通真實 SQL Server 測試庫之 `@SpringBootTest` 整合測試（嚴禁以 H2 取代 SQL Server）。
  * 必測高風險場景：三層悲觀鎖查詢語法與 `map-underscore-to-camel-case` 映射、進貨作廢雙重防呆（金流/儲值金防呆 + 庫存防穿底與維持 `avg_unit_cost` 不變）、儲值金不可變動帳本餘額檢核（$\ge 0$）、銷貨退回驗收（良品以原銷售單 `original_unit_cost` 回沖、瑕疵品不入 `on_hand`）、以及蝦皮兩階段匯入整批 Rollback（Phase 1 未綁定阻斷；Phase 2 缺貨須彙整全部缺口後全批回滾）。
* **驗收門檻**：每次提交前必須依該 Phase 異動範圍執行對應驗證，零編譯錯誤與零測試失敗方可宣告該 Phase 完成：
  * **後端驗證**：於 `backend/` 執行 `mvn test`。
  * **前端驗證（進入前端階段、建立 `frontend/` 後）**：於 `frontend/` 加跑 `npx nuxi typecheck` 與 `npm run generate`（Phase 1～3 尚未建立 `frontend/` 前免跑前端驗證指令）。

---

## 5. 跨階段交接協議（`HANDOFF.md`）

* **啟動必讀**：每次開啟新 Session 動工前，Agent 必須先讀取 `CONVENTIONS.md` 與專案根目錄之 `HANDOFF.md`，確認目前進度後再執行變更。
* **結案必寫**：每完成一個開發階段（Phase），Agent 必須建立或覆寫更新專案根目錄之 **`HANDOFF.md`**，且強制包含以下 4 個固定章節：
  1. **已完成之功能模組與 API 清單**：列明模組路徑、已實作 Endpoint（Method + Path）與前端對應頁面。
  2. **已執行之 Flyway Migration 版本號**：列明最新腳本檔名（如 `V1__init_schema.sql`）與核心資料表異動摘要。
  3. **已通過之測試項目**：列明執行之單元測試、SQL Server 整合測試與前端建置驗證清單及結果。
  4. **下一階段（Next Phase）起手式與注意事項**：明確指出下一個 Phase 的首要任務、待銜接之 Service/API 契約、已知限制或須特別留意之防呆細節。