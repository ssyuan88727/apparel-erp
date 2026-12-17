package com.apparel.erp;

import com.apparel.erp.auth.domain.User;
import com.apparel.erp.auth.mapper.UserMapper;
import com.apparel.erp.catalog.dto.CreateShopeeSkuMappingRequest;
import com.apparel.erp.catalog.dto.CreateSkuItemRequest;
import com.apparel.erp.catalog.dto.CreateSupplierRequest;
import com.apparel.erp.catalog.dto.CreateSupplierSkuMappingRequest;
import com.apparel.erp.catalog.dto.PatchShopeeSkuMappingRequest;
import com.apparel.erp.catalog.dto.ShopeeSkuMappingResponse;
import com.apparel.erp.catalog.dto.SkuLookupItem;
import com.apparel.erp.catalog.dto.SpuBatchMatrixRequest;
import com.apparel.erp.catalog.dto.SpuResponse;
import com.apparel.erp.catalog.dto.SupplierResponse;
import com.apparel.erp.catalog.dto.UpdateSupplierRequest;
import com.apparel.erp.catalog.service.MappingService;
import com.apparel.erp.catalog.service.SpuService;
import com.apparel.erp.catalog.service.SupplierService;
import com.apparel.erp.common.exception.BatchImportValidationException;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.security.JwtTokenProvider;
import com.apparel.erp.dashboard.dto.DailySalesTrendPoint;
import com.apparel.erp.dashboard.dto.DashboardSummaryResponse;
import com.apparel.erp.dashboard.dto.TopSellingSkuResponse;
import com.apparel.erp.dashboard.service.DashboardService;
import com.apparel.erp.inventory.domain.AdjustmentReasonType;
import com.apparel.erp.inventory.domain.SkuInventory;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentItemRequest;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentRequest;
import com.apparel.erp.inventory.dto.InventoryLedgerItem;
import com.apparel.erp.inventory.mapper.SkuInventoryMapper;
import com.apparel.erp.inventory.service.InventoryAdjustmentService;
import com.apparel.erp.inventory.service.InventoryQueryService;
import com.apparel.erp.purchasing.domain.PaymentMethod;
import com.apparel.erp.purchasing.dto.CreatePurchaseOrderItemRequest;
import com.apparel.erp.purchasing.dto.CreatePurchaseOrderRequest;
import com.apparel.erp.purchasing.dto.CreatePurchasePaymentRequest;
import com.apparel.erp.purchasing.dto.PurchaseOrderDetailResponse;
import com.apparel.erp.purchasing.service.PurchaseOrderService;
import com.apparel.erp.purchasing.service.PurchasePaymentService;
import com.apparel.erp.sales.domain.DefectiveDisposition;
import com.apparel.erp.sales.domain.ExcelSystemField;
import com.apparel.erp.sales.domain.SalesOrderStatus;
import com.apparel.erp.sales.domain.SalesReturnStatus;
import com.apparel.erp.sales.dto.ExcelColumnMappingItemRequest;
import com.apparel.erp.sales.dto.ExcelColumnMappingResponse;
import com.apparel.erp.sales.dto.InspectSalesReturnItemRequest;
import com.apparel.erp.sales.dto.InspectSalesReturnRequest;
import com.apparel.erp.sales.dto.SalesOrderDetailResponse;
import com.apparel.erp.sales.dto.SalesOrderSummaryResponse;
import com.apparel.erp.sales.dto.SalesReturnResponse;
import com.apparel.erp.sales.dto.ShopeeImportSummaryResponse;
import com.apparel.erp.sales.dto.UpdateExcelColumnMappingsRequest;
import com.apparel.erp.sales.service.ExcelColumnMappingService;
import com.apparel.erp.sales.service.SalesOrderService;
import com.apparel.erp.sales.service.SalesReturnService;
import com.apparel.erp.sales.service.ShopeeExcelParser;
import com.apparel.erp.sales.service.ShopeeImportPhase2Executor;
import com.apparel.erp.sales.service.ShopeeImportService;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.poifs.crypt.EncryptionInfo;
import org.apache.poi.poifs.crypt.EncryptionMode;
import org.apache.poi.poifs.crypt.Encryptor;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase3SalesDashboardIntegrationTest {

    private static final List<String> DEFAULT_HEADERS = List.of(
            "訂單編號", "訂單狀態", "訂單成立日期", "訂單完成時間",
            "商品ID", "規格ID", "商品名稱", "商品選項名稱",
            "數量", "退貨數量", "商品活動價格",
            "商品總價", "買家支付運費", "賣家負擔優惠券", "賣家負擔蝦幣回饋券",
            "成交手續費", "其他服務費", "金流與系統處理費", "退貨運費"
    );

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private SpuService spuService;

    @Autowired
    private SupplierService supplierService;

    @Autowired
    private MappingService mappingService;

    @Autowired
    private SkuInventoryMapper skuInventoryMapper;

    @Autowired
    private InventoryQueryService inventoryQueryService;

    @Autowired
    private InventoryAdjustmentService inventoryAdjustmentService;

    @Autowired
    private PurchaseOrderService purchaseOrderService;

    @Autowired
    private PurchasePaymentService purchasePaymentService;

    @Autowired
    private ExcelColumnMappingService excelColumnMappingService;

    @Autowired
    private ShopeeImportService shopeeImportService;

    @Autowired
    private SalesOrderService salesOrderService;

    @Autowired
    private SalesReturnService salesReturnService;

    @Autowired
    private DashboardService dashboardService;

    private Long operatorId;
    private String jwtToken;

    @BeforeEach
    void setUpAuth() {
        User admin = userMapper.findByUsername("testadmin")
                .orElseThrow(() -> new IllegalStateException("AdminInitializer should have created testadmin"));
        operatorId = admin.getId();
        jwtToken = jwtTokenProvider.generateToken(admin.getId(), admin.getUsername());
    }

    private SpuResponse createTwoSkuSpu(String spuCode, String skuCode1, String skuCode2) {
        return spuService.createSpuBatchMatrix(new SpuBatchMatrixRequest(
                spuCode,
                "Phase3 測試款式 " + spuCode,
                "上衣",
                "Phase 3 SQL Server 整合測試商品",
                List.of(
                        new CreateSkuItemRequest(skuCode1, "黑色", "M", new BigDecimal("590.00")),
                        new CreateSkuItemRequest(skuCode2, "燕麥色", "F", new BigDecimal("690.00"))
                )
        ));
    }

    private void addOpeningStock(Long skuId, int qty, BigDecimal unitCost) {
        inventoryAdjustmentService.createAndPostAdjustment(new CreateInventoryAdjustmentRequest(
                AdjustmentReasonType.SURPLUS,
                OffsetDateTime.of(2026, 12, 1, 2, 0, 0, 0, ZoneOffset.UTC),
                "Phase3 期初開帳",
                List.of(new CreateInventoryAdjustmentItemRequest(skuId, qty, unitCost, "期初"))
        ), operatorId);
    }

    private byte[] buildXlsx(List<String> headers, List<List<Object>> rows) throws IOException {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("orders");
            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < headers.size(); c++) {
                headerRow.createCell(c).setCellValue(headers.get(c));
            }
            for (int r = 0; r < rows.size(); r++) {
                Row row = sheet.createRow(r + 1);
                List<Object> values = rows.get(r);
                for (int c = 0; c < values.size(); c++) {
                    Object val = values.get(c);
                    if (val == null) {
                        continue;
                    }
                    if (val instanceof Number n) {
                        row.createCell(c).setCellValue(n.doubleValue());
                    } else {
                        row.createCell(c).setCellValue(val.toString());
                    }
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private List<Object> shopeeRow(
            String orderNo, String status, String createdAt, String completedAt,
            String itemId, String modelId, String itemName, String modelName,
            Object qtyOrdered, Object qtyReturned, Object unitPrice,
            Object productTotal, Object buyerShipFee, Object sellerVoucher, Object sellerCoin,
            Object txFee, Object serviceFee, Object payFee, Object retShipFee) {
        List<Object> row = new ArrayList<>();
        row.add(orderNo);
        row.add(status);
        row.add(createdAt);
        row.add(completedAt);
        row.add(itemId);
        row.add(modelId);
        row.add(itemName);
        row.add(modelName);
        row.add(qtyOrdered);
        row.add(qtyReturned);
        row.add(unitPrice);
        row.add(productTotal);
        row.add(buyerShipFee);
        row.add(sellerVoucher);
        row.add(sellerCoin);
        row.add(txFee);
        row.add(serviceFee);
        row.add(payFee);
        row.add(retShipFee);
        return row;
    }

    @Test
    @Transactional
    @DisplayName("QA 補強：停用廠商貨號映射不於 lookupSkus 露出，且查詢參數型別錯誤回傳 HTTP 400")
    void qaFixesShouldExcludeInactiveSupplierInLookupAndReturn400OnTypeMismatch() throws Exception {
        SpuResponse spu = createTwoSkuSpu("SPU-P3-QA01", "P3QA-BLK-M", "P3QA-OAT-F");
        Long skuId = spu.skus().get(0).id();

        SupplierResponse activeSup = supplierService.createSupplier(new CreateSupplierRequest(
                "SUP-P3-ACT", "啟用廠商", "王小明", "0911-000-111", null, null));
        SupplierResponse inactiveSup = supplierService.createSupplier(new CreateSupplierRequest(
                "SUP-P3-INACT", "停用廠商", "林小華", "0922-000-222", null, null));

        mappingService.createSupplierSkuMapping(new CreateSupplierSkuMappingRequest(
                activeSup.id(), skuId, "ACT-SUP-CODE-99", new BigDecimal("180.00")));
        mappingService.createSupplierSkuMapping(new CreateSupplierSkuMappingRequest(
                inactiveSup.id(), skuId, "INACT-SUP-CODE-88", new BigDecimal("170.00")));

        // Deactivate inactiveSup
        supplierService.updateSupplier(inactiveSup.id(), new UpdateSupplierRequest(
                "停用廠商", "林小華", "0922-000-222", null, null, false));

        // Searching by inactive supplier's SKU code must return empty
        List<SkuLookupItem> byInactiveCode = spuService.lookupSkus("INACT-SUP-CODE-88", null, 20);
        assertThat(byInactiveCode).isEmpty();

        // Searching by internal SKU code must ONLY show active supplier mapping, never inactive supplier
        List<SkuLookupItem> byInternalCode = spuService.lookupSkus("P3QA-BLK-M", null, 20);
        assertThat(byInternalCode).hasSize(1);
        assertThat(byInternalCode.get(0).supplierId()).isEqualTo(activeSup.id());
        assertThat(byInternalCode.get(0).supplierSkuCode()).isEqualTo("ACT-SUP-CODE-99");

        // MethodArgumentTypeMismatchException -> HTTP 400 BAD_REQUEST (not 500)
        mockMvc.perform(get("/api/v1/sales-orders")
                        .param("status", "NOT_A_VALID_STATUS")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));

        mockMvc.perform(get("/api/v1/sales-orders")
                        .param("startDate", "2026-99-99")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));
    }

    @Test
    @Transactional
    @DisplayName("Flyway V2 種子資料與蝦皮欄位標題對照查詢、檢核及更新")
    void flywayV2SeedAndColumnMappingsApiShouldWork() {
        Integer v2Count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.flyway_schema_history WHERE version = '2' AND success = 1",
                Integer.class);
        assertThat(v2Count).isEqualTo(1);

        List<ExcelColumnMappingResponse> seeded = excelColumnMappingService.listMappings();
        assertThat(seeded).hasSize(19);
        assertThat(seeded.stream().filter(ExcelColumnMappingResponse::isRequired).count()).isEqualTo(18);
        assertThat(seeded).anyMatch(m -> "SELLER_COIN_CASHBACK".equals(m.systemFieldKey())
                && "賣家負擔蝦幣回饋券".equals(m.excelHeaderName()));

        // Missing required field -> 400
        assertThatThrownBy(() -> excelColumnMappingService.updateMappings(new UpdateExcelColumnMappingsRequest(
                List.of(new ExcelColumnMappingItemRequest("ORDER_NO", "訂單編號"))
        )))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo("MISSING_REQUIRED_COLUMN_MAPPING"));

        // Update valid mapping (customize UNIT_PRICE header name)
        List<ExcelColumnMappingItemRequest> customReq = seeded.stream()
                .map(m -> "UNIT_PRICE".equals(m.systemFieldKey())
                        ? new ExcelColumnMappingItemRequest(m.systemFieldKey(), "自訂成交單價欄")
                        : new ExcelColumnMappingItemRequest(m.systemFieldKey(), m.excelHeaderName()))
                .toList();
        List<ExcelColumnMappingResponse> updated = excelColumnMappingService.updateMappings(
                new UpdateExcelColumnMappingsRequest(customReq));
        assertThat(updated).anyMatch(m -> "UNIT_PRICE".equals(m.systemFieldKey())
                && "自訂成交單價欄".equals(m.excelHeaderName()));
    }

    @Test
    @Transactional
    @DisplayName("蝦皮匯入 Phase 1 預檢：缺必填標題、未知狀態蒐集、未綁定/停用映射阻斷、忽略尚未付款與同單重複商品聚合")
    void shopeeImportPhase1ValidationsNormalizationAndAggregationShouldWork() throws IOException {
        SpuResponse spu = createTwoSkuSpu("SPU-P3-PH1", "P3PH1-BLK-M", "P3PH1-OAT-F");
        Long sku1Id = spu.skus().get(0).id();
        Long sku2Id = spu.skus().get(1).id();
        addOpeningStock(sku1Id, 10, new BigDecimal("100.0000"));

        mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest(
                "10001_20001", "🔥韓系針織上衣", "黑色/M", sku1Id));
        ShopeeSkuMappingResponse inactiveMap = mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest(
                "10001_20002", "🔥韓系針織上衣", "燕麥色/F", sku2Id));
        mappingService.patchShopeeSkuMapping(inactiveMap.id(), new PatchShopeeSkuMappingRequest(
                null, null, null, false));

        // 1. Missing required header -> MISSING_EXCEL_COLUMNS
        byte[] missingHeaderXlsx = buildXlsx(List.of("訂單編號", "訂單狀態"), List.of(List.of("ORD-1", "待出貨")));
        assertThatThrownBy(() -> shopeeImportService.importShopeeExcel(
                new ByteArrayInputStream(missingHeaderXlsx), operatorId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo("MISSING_EXCEL_COLUMNS"));

        // 2. Unknown statuses -> PHASE_1_UNKNOWN_STATUS collecting ALL unknown orders
        byte[] unknownStatusXlsx = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-UNK-1", "退貨/退款審核中", "2026-12-15 10:00", null,
                        "10001", "20001", "🔥上衣", "黑/M", 1, 0, 500,
                        500, 60, 0, 0, 20, 10, 5, 0),
                shopeeRow("ORD-UNK-2", "爭議仲裁中", "2026-12-15 11:00", null,
                        "10001", "20001", "🔥上衣", "黑/M", 1, 0, 500,
                        500, 60, 0, 0, 20, 10, 5, 0)
        ));
        assertThatThrownBy(() -> shopeeImportService.importShopeeExcel(
                new ByteArrayInputStream(unknownStatusXlsx), operatorId))
                .isInstanceOf(BatchImportValidationException.class)
                .satisfies(ex -> {
                    BatchImportValidationException biv = (BatchImportValidationException) ex;
                    assertThat(biv.getPhase()).isEqualTo(ShopeeExcelParser.PHASE_1_UNKNOWN_STATUS);
                    assertThat(biv.getUnknownOrderStatuses()).hasSize(2);
                    assertThat(biv.getUnknownOrderStatuses().get(0).platformOrderNo()).isEqualTo("ORD-UNK-1");
                    assertThat(biv.getUnknownOrderStatuses().get(1).rawStatus()).isEqualTo("爭議仲裁中");
                });

        // 3. Unbound code + deactivated mapping -> PHASE_1_UNBOUND_SKU collecting ALL unbound codes
        byte[] unboundXlsx = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-UNB-1", "待出貨", "2026-12-15 10:00", null,
                        "10001", "20002", "🔥針織上衣", "燕麥色/F", 1, 0, 500,
                        500, 60, 0, 0, 20, 10, 5, 0),
                shopeeRow("ORD-UNB-2", "已完成", "2026-12-15 10:00", "2026-12-16 00:30:00",
                        "99999", "88888", "✨新品牛仔褲", "藍/L", 1, 0, 890,
                        890, 60, 0, 0, 30, 15, 10, 0)
        ));
        assertThatThrownBy(() -> shopeeImportService.importShopeeExcel(
                new ByteArrayInputStream(unboundXlsx), operatorId))
                .isInstanceOf(BatchImportValidationException.class)
                .satisfies(ex -> {
                    BatchImportValidationException biv = (BatchImportValidationException) ex;
                    assertThat(biv.getPhase()).isEqualTo(ShopeeExcelParser.PHASE_1_UNBOUND_SKU);
                    assertThat(biv.getUnboundMappings()).hasSize(2);
                    assertThat(biv.getUnboundMappings().get(0).shopeeItemModelCode()).isEqualTo("10001_20002");
                    assertThat(biv.getUnboundMappings().get(1).shopeeItemModelCode()).isEqualTo("99999_88888");
                });

        // 4. Unpaid ignored + duplicate shopee_item_model_code aggregation + negative fees abs() + Asia/Taipei -> UTC
        // Duplicate rows for 10001_20001: (qty=2, ret=0, price=100.00) + (qty=1, ret=1, price=131.00)
        // => merged qty=3, ret=1, weighted unit_price = (200 + 131) / 3 = 110.33 (HALF_UP)
        // Fees entered as negative values: voucher=-20, coin=-15, tx=-30, service=-10, pay=-5, retShip=-60
        // productTotal = 331.00, buyerShippingFee = 60.00 (EXCLUDED from grossProfit), totalCogs = 3 * 100 = 300.00
        // grossProfit = 331.00 - 20 - 15 - 30 - 10 - 5 - 60 - 300.00 = -109.00
        byte[] validXlsx = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-UNPAID-1", "尚未付款", "2026-12-15 09:00", null,
                        "99999", "99999", "未付款忽略即使未綁定", "X", 1, 0, 100,
                        100, 60, 0, 0, 0, 0, 0, 0),
                shopeeRow("ORD-AGG-1", "已完成", "2026-12-15 20:00:00", "2026-12-16 00:30:00",
                        "10001", "20001", "🔥韓系針織上衣", "黑色/M", 2, 0, "100.00",
                        "331.00", "60.00", "-20.00", "-15.00", "-30.00", "-10.00", "-5.00", "-60.00"),
                shopeeRow("ORD-AGG-1", "已完成", "2026-12-15 20:00:00", "2026-12-16 00:30:00",
                        "10001", "20001", "🔥韓系針織上衣", "黑色/M", 1, 1, "131.00",
                        "331.00", "60.00", "-20.00", "-15.00", "-30.00", "-10.00", "-5.00", "-60.00")
        ));

        ShopeeImportSummaryResponse summary = shopeeImportService.importShopeeExcel(
                new ByteArrayInputStream(validXlsx), operatorId);
        assertThat(summary.totalProcessedOrders()).isEqualTo(1);
        assertThat(summary.createdOrders()).isEqualTo(1);
        assertThat(summary.ignoredUnpaidOrders()).isEqualTo(1);
        assertThat(summary.salesReturnsCreated()).isEqualTo(1);

        PageResponse<SalesOrderSummaryResponse> page = salesOrderService.listSalesOrders(
                SalesOrderStatus.COMPLETED, "ORD-AGG-1",
                LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 16), 1, 20);
        assertThat(page.totalElements()).isEqualTo(1);
        SalesOrderDetailResponse detail = salesOrderService.getSalesOrderDetail(page.items().get(0).id());

        // 2026-12-16 00:30:00 Asia/Taipei == 2026-12-15T16:30:00Z UTC
        assertThat(detail.completedAt().toInstant()).isEqualTo(Instant.parse("2026-12-15T16:30:00Z"));
        assertThat(detail.sellerVoucher()).isEqualByComparingTo("20.00");
        assertThat(detail.sellerCoinCashback()).isEqualByComparingTo("15.00");
        assertThat(detail.transactionFee()).isEqualByComparingTo("30.00");
        assertThat(detail.serviceFee()).isEqualByComparingTo("10.00");
        assertThat(detail.paymentProcessingFee()).isEqualByComparingTo("5.00");
        assertThat(detail.returnShippingFee()).isEqualByComparingTo("60.00");
        assertThat(detail.totalCogs()).isEqualByComparingTo("300.00");
        assertThat(detail.grossProfit()).isEqualByComparingTo("-109.00");

        assertThat(detail.items()).hasSize(1);
        assertThat(detail.items().get(0).quantity()).isEqualTo(3);
        assertThat(detail.items().get(0).returnedQuantity()).isEqualTo(1);
        assertThat(detail.items().get(0).unitPrice()).isEqualByComparingTo("110.33");
        assertThat(detail.items().get(0).unitCostSnapshot()).isEqualByComparingTo("100.0000");

        // Verify sales return auto-created with PENDING_INSPECTION and stock NOT re-added yet (10 - 3 = 7)
        assertThat(detail.salesReturns()).hasSize(1);
        assertThat(detail.salesReturns().get(0).returnNo()).startsWith("SR-");
        assertThat(detail.salesReturns().get(0).status()).isEqualTo("PENDING_INSPECTION");
        assertThat(detail.salesReturns().get(0).items().get(0).returnQty()).isEqualTo(1);
        assertThat(detail.salesReturns().get(0).items().get(0).originalUnitCost()).isEqualByComparingTo("100.0000");

        SkuInventory invAfter = skuInventoryMapper.findBySkuId(sku1Id).orElseThrow();
        assertThat(invAfter.getOnHand()).isEqualTo(7);
    }

    @Test
    @DisplayName("蝦皮匯入 Phase 2 整批原子性 Rollback（真實 SQL Server 交易回滾）：多筆缺貨須完整蒐集且全批零寫入")
    void shopeeImportPhase2ShouldCollectAllShortagesAndRollbackEntireTransactionOnRealSqlServer() throws IOException {
        // Non-@Transactional test so Phase2Executor runs its own real SQL Server transaction!
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        SpuResponse spu = createTwoSkuSpu("SPU-RB-" + suffix, "RB-A-" + suffix, "RB-B-" + suffix);
        Long skuA = spu.skus().get(0).id();
        Long skuB = spu.skus().get(1).id();

        try {
            addOpeningStock(skuA, 2, new BigDecimal("150.0000"));
            addOpeningStock(skuB, 1, new BigDecimal("200.0000"));

            String codeA = "70001_" + suffix;
            String codeB = "70002_" + suffix;
            mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest(codeA, "商品A", "黑/M", skuA));
            mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest(codeB, "商品B", "白/F", skuB));

            String ordReserve = "ORD-RB-RES-" + suffix;
            String ordOk = "ORD-RB-OK-" + suffix;
            String ordShort1 = "ORD-RB-SH1-" + suffix;
            String ordShort2 = "ORD-RB-SH2-" + suffix;

            // Batch has:
            // 1. ordReserve: TO_SHIP (would reserve 1 of skuA)
            // 2. ordOk: COMPLETED qty=2 of skuA with returned=1 (consumes all 2 on_hand of skuA and creates a sales return!)
            // 3. ordShort1: COMPLETED qty=1 of skuA (now on_hand=0 -> shortage 1!)
            // 4. ordShort2: COMPLETED qty=3 of skuB (on_hand=1 -> shortage 2!)
            byte[] xlsx = buildXlsx(DEFAULT_HEADERS, List.of(
                    shopeeRow(ordReserve, "待出貨", "2026-12-15 10:00", null,
                            "70001", suffix, "商品A", "黑/M", 1, 0, 500,
                            500, 60, 0, 0, 20, 10, 5, 0),
                    shopeeRow(ordOk, "已完成", "2026-12-15 11:00", "2026-12-16 10:00",
                            "70001", suffix, "商品A", "黑/M", 2, 1, 500,
                            1000, 60, 0, 0, 40, 20, 10, 0),
                    shopeeRow(ordShort1, "已完成", "2026-12-15 12:00", "2026-12-16 11:00",
                            "70001", suffix, "商品A", "黑/M", 1, 0, 500,
                            500, 60, 0, 0, 20, 10, 5, 0),
                    shopeeRow(ordShort2, "已完成", "2026-12-15 13:00", "2026-12-16 12:00",
                            "70002", suffix, "商品B", "白/F", 3, 0, 600,
                            1800, 60, 0, 0, 60, 30, 15, 0)
            ));

            assertThatThrownBy(() -> shopeeImportService.importShopeeExcel(
                    new ByteArrayInputStream(xlsx), operatorId))
                    .isInstanceOf(BatchImportValidationException.class)
                    .satisfies(ex -> {
                        BatchImportValidationException biv = (BatchImportValidationException) ex;
                        assertThat(biv.getPhase()).isEqualTo(ShopeeImportPhase2Executor.PHASE_2_INSUFFICIENT_STOCK);
                        // MUST collect BOTH shortages without aborting on the first one!
                        assertThat(biv.getStockShortages()).hasSize(2);
                        assertThat(biv.getStockShortages().get(0).platformOrderNo()).isEqualTo(ordShort1);
                        assertThat(biv.getStockShortages().get(0).internalSkuCode()).isEqualTo("RB-A-" + suffix);
                        assertThat(biv.getStockShortages().get(0).requiredQty()).isEqualTo(1);
                        assertThat(biv.getStockShortages().get(0).currentOnHand()).isEqualTo(0);
                        assertThat(biv.getStockShortages().get(0).shortageQty()).isEqualTo(1);

                        assertThat(biv.getStockShortages().get(1).platformOrderNo()).isEqualTo(ordShort2);
                        assertThat(biv.getStockShortages().get(1).internalSkuCode()).isEqualTo("RB-B-" + suffix);
                        assertThat(biv.getStockShortages().get(1).requiredQty()).isEqualTo(3);
                        assertThat(biv.getStockShortages().get(1).currentOnHand()).isEqualTo(1);
                        assertThat(biv.getStockShortages().get(1).shortageQty()).isEqualTo(2);
                    });

            // Verify REAL SQL Server rollback: ZERO orders, ZERO returns, inventories untouched!
            Integer orderCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM dbo.sales_orders WHERE platform_order_no IN (?, ?, ?, ?)",
                    Integer.class, ordReserve, ordOk, ordShort1, ordShort2);
            assertThat(orderCount).isEqualTo(0);

            SkuInventory invA = skuInventoryMapper.findBySkuId(skuA).orElseThrow();
            SkuInventory invB = skuInventoryMapper.findBySkuId(skuB).orElseThrow();
            assertThat(invA.getOnHand()).isEqualTo(2);
            assertThat(invA.getReserved()).isEqualTo(0);
            assertThat(invB.getOnHand()).isEqualTo(1);
            assertThat(invB.getReserved()).isEqualTo(0);

            Integer salesLedgerCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM dbo.inventory_ledger WHERE sku_id IN (?, ?) AND reference_type = N'SALES_ORDER'",
                    Integer.class, skuA, skuB);
            assertThat(salesLedgerCount).isEqualTo(0);
        } finally {
            // Cleanup committed test master/opening data for this non-@Transactional test
            jdbcTemplate.update("DELETE FROM dbo.shopee_sku_mappings WHERE sku_id IN (?, ?)", skuA, skuB);
            jdbcTemplate.update("DELETE FROM dbo.inventory_ledger WHERE sku_id IN (?, ?)", skuA, skuB);
            List<Long> adjIds = jdbcTemplate.queryForList(
                    "SELECT DISTINCT adjustment_id FROM dbo.inventory_adjustment_items WHERE sku_id IN (?, ?)",
                    Long.class, skuA, skuB);
            jdbcTemplate.update("DELETE FROM dbo.inventory_adjustment_items WHERE sku_id IN (?, ?)", skuA, skuB);
            for (Long adjId : adjIds) {
                jdbcTemplate.update("DELETE FROM dbo.inventory_adjustments WHERE id = ?", adjId);
            }
            jdbcTemplate.update("DELETE FROM dbo.sku_inventories WHERE sku_id IN (?, ?)", skuA, skuB);
            jdbcTemplate.update("DELETE FROM dbo.skus WHERE id IN (?, ?)", skuA, skuB);
            jdbcTemplate.update("DELETE FROM dbo.spus WHERE id = ?", spu.id());
        }
    }

    @Test
    @Transactional
    @DisplayName("完整狀態機推進、費用覆寫、不成立禁生銷退、已完成重匯退貨增量與銷退驗收（原銷售成本回沖 + 瑕疵品不回倉）")
    void fullStateMachineAndSalesReturnInspectionShouldFollowAllRules() throws IOException {
        SpuResponse spu = createTwoSkuSpu("SPU-P3-SM", "P3SM-BLK-M", "P3SM-OAT-F");
        Long sku1Id = spu.skus().get(0).id();
        Long sku2Id = spu.skus().get(1).id();

        // Opening stock: sku1 on_hand=10 @ 100.0000; sku2 on_hand=5 @ 200.0000
        addOpeningStock(sku1Id, 10, new BigDecimal("100.0000"));
        addOpeningStock(sku2Id, 5, new BigDecimal("200.0000"));

        mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest("20001_1", "顯瘦T", "黑/M", sku1Id));
        mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest("20002_2", "針織衫", "燕麥/F", sku2Id));

        // Import 1: ORD-FLOW (TO_SHIP), ORD-CAN1 (TO_SHIP), ORD-CAN2 (new CANCELLED with returned=1!)
        byte[] batch1 = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-FLOW", "待出貨", "2026-12-10 10:00", null,
                        "20001", "1", "顯瘦T", "黑/M", 4, 0, 500,
                        2000, 60, 100, 20, 80, 40, 20, 0),
                shopeeRow("ORD-CAN1", "待出貨", "2026-12-10 11:00", null,
                        "20002", "2", "針織衫", "燕麥/F", 2, 0, 600,
                        1200, 60, 0, 0, 50, 25, 10, 0),
                shopeeRow("ORD-CAN2", "不成立", "2026-12-10 12:00", null,
                        "20002", "2", "針織衫", "燕麥/F", 1, 1, 600,
                        600, 60, 0, 0, 0, 0, 0, 0)
        ));
        ShopeeImportSummaryResponse s1 = shopeeImportService.importShopeeExcel(new ByteArrayInputStream(batch1), operatorId);
        assertThat(s1.createdOrders()).isEqualTo(3);
        assertThat(s1.salesReturnsCreated()).isEqualTo(0); // CANCELLED must NEVER create sales return!

        assertThat(skuInventoryMapper.findBySkuId(sku1Id).orElseThrow().getReserved()).isEqualTo(4);
        assertThat(skuInventoryMapper.findBySkuId(sku1Id).orElseThrow().getOnHand()).isEqualTo(10);
        assertThat(skuInventoryMapper.findBySkuId(sku2Id).orElseThrow().getReserved()).isEqualTo(2);

        // Import 2: ORD-FLOW -> SHIPPING (fees updated), ORD-CAN1 -> CANCELLED (even with returned=2 -> NO sales return!)
        byte[] batch2 = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-FLOW", "運送中", "2026-12-10 10:00", null,
                        "20001", "1", "顯瘦T", "黑/M", 4, 0, 500,
                        2000, 60, 100, 50, 90, 45, 25, 0),
                shopeeRow("ORD-CAN1", "不成立", "2026-12-10 11:00", null,
                        "20002", "2", "針織衫", "燕麥/F", 2, 2, 600,
                        1200, 60, 0, 0, 0, 0, 0, 0)
        ));
        ShopeeImportSummaryResponse s2 = shopeeImportService.importShopeeExcel(new ByteArrayInputStream(batch2), operatorId);
        assertThat(s2.updatedOrders()).isEqualTo(2);
        assertThat(s2.salesReturnsCreated()).isEqualTo(0); // CANCELLED strictly generates NO sales return!

        // sku2 reserved released back to 0; sku1 still reserved=4
        assertThat(skuInventoryMapper.findBySkuId(sku2Id).orElseThrow().getReserved()).isEqualTo(0);
        assertThat(skuInventoryMapper.findBySkuId(sku1Id).orElseThrow().getReserved()).isEqualTo(4);

        // Import 3: ORD-FLOW -> COMPLETED with final updated fees and returned=1
        // Fees: productTotal=2000, buyerShip=60 (excluded), voucher=100, coin=50, tx=100, service=50, pay=30, retShip=60
        // totalCogs = 4 * 100.0000 = 400.00
        // grossProfit = 2000 - 100 - 50 - 100 - 50 - 30 - 60 - 400 = 1210.00
        byte[] batch3 = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-FLOW", "已完成", "2026-12-10 10:00", "2026-12-12 15:00:00",
                        "20001", "1", "顯瘦T", "黑/M", 4, 1, 500,
                        2000, 60, 100, 50, 100, 50, 30, 60)
        ));
        ShopeeImportSummaryResponse s3 = shopeeImportService.importShopeeExcel(new ByteArrayInputStream(batch3), operatorId);
        assertThat(s3.updatedOrders()).isEqualTo(1);
        assertThat(s3.salesReturnsCreated()).isEqualTo(1);

        SkuInventory sku1AfterShip = skuInventoryMapper.findBySkuId(sku1Id).orElseThrow();
        assertThat(sku1AfterShip.getReserved()).isEqualTo(0);
        assertThat(sku1AfterShip.getOnHand()).isEqualTo(6); // 10 - 4

        SalesOrderSummaryResponse flowSummary = salesOrderService.listSalesOrders(
                SalesOrderStatus.COMPLETED, "ORD-FLOW", null, null, 1, 10).items().get(0);
        SalesOrderDetailResponse flowDetail = salesOrderService.getSalesOrderDetail(flowSummary.id());
        assertThat(flowDetail.totalCogs()).isEqualByComparingTo("400.00");
        assertThat(flowDetail.grossProfit()).isEqualByComparingTo("1210.00");
        assertThat(flowDetail.sellerCoinCashback()).isEqualByComparingTo("50.00");

        // Import 4: Re-import ORD-FLOW COMPLETED with NO change -> skipped!
        ShopeeImportSummaryResponse s4 = shopeeImportService.importShopeeExcel(new ByteArrayInputStream(batch3), operatorId);
        assertThat(s4.skippedOrders()).isEqualTo(1);
        assertThat(s4.salesReturnsCreated()).isEqualTo(0);

        // Import 5: Re-import ORD-FLOW COMPLETED with returned_quantity increased from 1 -> 4 (delta = 3)
        byte[] batch5 = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-FLOW", "已完成", "2026-12-10 10:00", "2026-12-12 15:00:00",
                        "20001", "1", "顯瘦T", "黑/M", 4, 4, 500,
                        2000, 60, 100, 50, 100, 50, 30, 60)
        ));
        ShopeeImportSummaryResponse s5 = shopeeImportService.importShopeeExcel(new ByteArrayInputStream(batch5), operatorId);
        assertThat(s5.updatedOrders()).isEqualTo(1);
        assertThat(s5.salesReturnsCreated()).isEqualTo(1);

        // Now raise sku1's current avg_unit_cost via a new purchase order BEFORE inspecting the delta=3 sales return!
        // Current sku1: on_hand=6 @ 100.0000. Purchase 6 @ 300.0000 -> on_hand=12, avg_unit_cost=200.0000
        SupplierResponse sup = supplierService.createSupplier(new CreateSupplierRequest(
                "SUP-P3-COST", "成本測試廠商", null, null, null, null));
        purchaseOrderService.createAndPostPurchaseOrder(new CreatePurchaseOrderRequest(
                sup.id(), OffsetDateTime.of(2026, 12, 13, 2, 0, 0, 0, ZoneOffset.UTC), "調高均價進貨",
                List.of(new CreatePurchaseOrderItemRequest(sku1Id, "SC-1", 6, new BigDecimal("300.0000")))
        ), operatorId);
        SkuInventory sku1BeforeInspect = skuInventoryMapper.findBySkuId(sku1Id).orElseThrow();
        assertThat(sku1BeforeInspect.getOnHand()).isEqualTo(12);
        assertThat(sku1BeforeInspect.getAvgUnitCost()).isEqualByComparingTo("200.0000");

        // Find the delta=3 PENDING_INSPECTION sales return
        PageResponse<SalesReturnResponse> pendingReturns = salesReturnService.listSalesReturns(
                SalesReturnStatus.PENDING_INSPECTION, "ORD-FLOW", null, null, 1, 20);
        assertThat(pendingReturns.totalElements()).isEqualTo(2);
        SalesReturnResponse delta3Return = pendingReturns.items().stream()
                .filter(r -> r.totalReturnQty() == 3)
                .findFirst()
                .orElseThrow();
        Long returnItemId = delta3Return.items().get(0).id();

        // Guardrail 1: good + defective != return_qty -> 400
        assertThatThrownBy(() -> salesReturnService.inspectSalesReturn(
                delta3Return.id(),
                new InspectSalesReturnRequest(
                        List.of(new InspectSalesReturnItemRequest(returnItemId, 1, 1, DefectiveDisposition.SCRAP)),
                        null),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo("INVALID_INSPECTION_QUANTITY"));

        // Guardrail 2: defective > 0 without disposition -> 400
        assertThatThrownBy(() -> salesReturnService.inspectSalesReturn(
                delta3Return.id(),
                new InspectSalesReturnRequest(
                        List.of(new InspectSalesReturnItemRequest(returnItemId, 2, 1, null)),
                        null),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo("MISSING_DEFECTIVE_DISPOSITION"));

        // Guardrail 3: defective == 0 with non-null disposition -> 400
        assertThatThrownBy(() -> salesReturnService.inspectSalesReturn(
                delta3Return.id(),
                new InspectSalesReturnRequest(
                        List.of(new InspectSalesReturnItemRequest(returnItemId, 3, 0, DefectiveDisposition.SCRAP)),
                        null),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo("UNEXPECTED_DEFECTIVE_DISPOSITION"));

        // Valid inspection: good=2, defective=1 (SCRAP)
        // Good items MUST re-enter at original_unit_cost = 100.0000 (NOT current 200.0000!)
        // New avg_unit_cost = (12 * 200.0000 + 2 * 100.0000) / (12 + 2) = 2600 / 14 = 185.7143 (HALF_UP)
        // Defective item (1) must NOT enter on_hand => new on_hand = 12 + 2 = 14
        SalesReturnResponse completedReturn = salesReturnService.inspectSalesReturn(
                delta3Return.id(),
                new InspectSalesReturnRequest(
                        List.of(new InspectSalesReturnItemRequest(returnItemId, 2, 1, DefectiveDisposition.SCRAP)),
                        "拆封驗收：2 良品入庫、1 破損報廢"),
                operatorId);
        assertThat(completedReturn.status()).isEqualTo("COMPLETED");
        assertThat(completedReturn.inspectedAt()).isNotNull();
        assertThat(completedReturn.inspectedBy()).isEqualTo(operatorId);
        assertThat(completedReturn.totalGoodQty()).isEqualTo(2);
        assertThat(completedReturn.totalDefectiveQty()).isEqualTo(1);

        SkuInventory sku1AfterInspect = skuInventoryMapper.findBySkuId(sku1Id).orElseThrow();
        assertThat(sku1AfterInspect.getOnHand()).isEqualTo(14);
        assertThat(sku1AfterInspect.getAvgUnitCost()).isEqualByComparingTo("185.7143");

        // Verify SALES_RETURN_GOOD_IN ledger entry recorded original_unit_cost = 100.0000
        PageResponse<InventoryLedgerItem> ledgerPage = inventoryQueryService.listSkuLedger(sku1Id, 1, 20);
        InventoryLedgerItem goodInLedger = ledgerPage.items().stream()
                .filter(l -> "SALES_RETURN_GOOD_IN".equals(l.changeType()))
                .findFirst()
                .orElseThrow();
        assertThat(goodInLedger.onHandDelta()).isEqualTo(2);
        assertThat(goodInLedger.transactionUnitCost()).isEqualByComparingTo("100.0000");
        assertThat(goodInLedger.avgUnitCostBefore()).isEqualByComparingTo("200.0000");
        assertThat(goodInLedger.avgUnitCostAfter()).isEqualByComparingTo("185.7143");

        // Re-inspecting COMPLETED sales return -> 409 CONFLICT
        assertThatThrownBy(() -> salesReturnService.inspectSalesReturn(
                delta3Return.id(),
                new InspectSalesReturnRequest(
                        List.of(new InspectSalesReturnItemRequest(returnItemId, 2, 1, DefectiveDisposition.SCRAP)),
                        null),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(be.getCode()).isEqualTo("SALES_RETURN_ALREADY_COMPLETED");
                });
    }

    @Test
    @Transactional
    @DisplayName("首頁營運儀表板：4 項警示 KPI、台灣時區換月/換日半開區間、近 30 日趨勢與淨銷量 Top 10 排行")
    void dashboardSummaryShouldComputeKpisTrendAndNetQuantityTop10Accurately() throws IOException {
        SpuResponse spu = createTwoSkuSpu("SPU-P3-DASH", "DASH-A-M", "DASH-B-F");
        Long skuA = spu.skus().get(0).id();
        Long skuB = spu.skus().get(1).id();

        // Give skuA stock 20 @ 100.0000; skuB stock 0 (will create pre-order shortage: on_hand 0 - reserved 3 = -3!)
        addOpeningStock(skuA, 20, new BigDecimal("100.0000"));

        // Purchase order + pending BANK_TRANSFER payment for KPI 3
        SupplierResponse sup = supplierService.createSupplier(new CreateSupplierRequest(
                "SUP-P3-DASH", "儀表板廠商", null, null, null, null));
        PurchaseOrderDetailResponse po = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(
                        sup.id(), OffsetDateTime.of(2026, 12, 1, 2, 0, 0, 0, ZoneOffset.UTC), null,
                        List.of(new CreatePurchaseOrderItemRequest(skuA, null, 10, new BigDecimal("100.0000")))
                ), operatorId);
        // Now skuA on_hand = 30 @ 100.0000; create pending BANK_TRANSFER of 555.00
        purchasePaymentService.createPayment(po.id(), new CreatePurchasePaymentRequest(
                PaymentMethod.BANK_TRANSFER, new BigDecimal("555.00"),
                OffsetDateTime.of(2026, 12, 10, 4, 0, 0, 0, ZoneOffset.UTC), "待確認匯款"
        ), operatorId);

        // Give another SPU/SKU for net quantity ranking comparison
        SpuResponse spu2 = createTwoSkuSpu("SPU-P3-DASH2", "DASH-C-M", "DASH-D-F");
        Long skuC = spu2.skus().get(0).id();
        addOpeningStock(skuC, 20, new BigDecimal("100.0000"));

        mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest("30001_1", "熱銷高退貨款", "黑/M", skuA));
        mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest("30002_1", "預購缺口款", "白/F", skuB));
        mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest("30003_1", "淨銷量冠軍款", "藍/M", skuC));

        // Reference time: 2026-12-16 12:00:00 Asia/Taipei == 2026-12-16T04:00:00Z
        Instant referenceNow = Instant.parse("2026-12-16T04:00:00Z");

        // Baseline snapshot before importing our dashboard test orders
        DashboardSummaryResponse before = dashboardService.getSummary(referenceNow);

        // Import orders:
        // 1. ORD-D-SHORT: TO_SHIP on skuB qty=3 -> skuB available = 0 - 3 = -3 (+1 shortage SKU!)
        // 2. ORD-D-DEC1: COMPLETED at 2026-12-01 00:10:00 Taipei (= 2026-11-30T16:10:00Z, MUST count in Dec 2026!)
        //    skuA qty=10, returned=8 => net qty = 2! productTotal=5000, fees=0, cogs=1000 => grossProfit=4000 (+1 pending return)
        // 3. ORD-D-DEC16: COMPLETED at 2026-12-16 00:30:00 Taipei (= 2026-12-15T16:30:00Z, MUST bucket on 2026-12-16!)
        //    skuC qty=5, returned=0 => net qty = 5! productTotal=3000, fees=0, cogs=500 => grossProfit=2500
        // 4. ORD-D-NOV30: COMPLETED at 2026-11-30 23:50:00 Taipei (= 2026-11-30T15:50:00Z, MUST NOT count in Dec monthly KPI,
        //    but IS inside last 30 days [2026-11-17..2026-12-16]!)
        //    skuC qty=1, returned=0 => net qty = 1; productTotal=600, cogs=100 => grossProfit=500
        // 5. ORD-D-CAN: CANCELLED on skuA qty=99 -> MUST NOT count in KPIs, trend, or Top 10!
        byte[] xlsx = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-D-SHORT", "待出貨", "2026-12-15 10:00", null,
                        "30002", "1", "預購缺口款", "白/F", 3, 0, 600,
                        1800, 60, 0, 0, 0, 0, 0, 0),
                shopeeRow("ORD-D-DEC1", "已完成", "2026-11-29 10:00", "2026-12-01 00:10:00",
                        "30001", "1", "熱銷高退貨款", "黑/M", 10, 8, 500,
                        5000, 60, 0, 0, 0, 0, 0, 0),
                shopeeRow("ORD-D-DEC16", "已完成", "2026-12-14 10:00", "2026-12-16 00:30:00",
                        "30003", "1", "淨銷量冠軍款", "藍/M", 5, 0, 600,
                        3000, 60, 0, 0, 0, 0, 0, 0),
                shopeeRow("ORD-D-NOV30", "已完成", "2026-11-28 10:00", "2026-11-30 23:50:00",
                        "30003", "1", "淨銷量冠軍款", "藍/M", 1, 0, 600,
                        600, 60, 0, 0, 0, 0, 0, 0),
                shopeeRow("ORD-D-CAN", "不成立", "2026-12-15 10:00", "2026-12-16 01:00:00",
                        "30001", "1", "熱銷高退貨款", "黑/M", 99, 0, 500,
                        49500, 60, 0, 0, 0, 0, 0, 0)
        ));
        shopeeImportService.importShopeeExcel(new ByteArrayInputStream(xlsx), operatorId);

        DashboardSummaryResponse after = dashboardService.getSummary(referenceNow);

        // KPI deltas
        assertThat(after.kpis().shortageSkuCount() - before.kpis().shortageSkuCount()).isEqualTo(1);
        assertThat(after.kpis().pendingInspectionReturnCount() - before.kpis().pendingInspectionReturnCount()).isEqualTo(1);
        assertThat(after.kpis().pendingTransferPaymentCount()).isGreaterThanOrEqualTo(1);
        assertThat(after.kpis().pendingTransferPaymentAmount()).isGreaterThanOrEqualTo(new BigDecimal("555.00"));

        // Monthly KPI (Dec 2026 Asia/Taipei): ONLY ORD-D-DEC1 (4000) + ORD-D-DEC16 (2500) = 2 orders, 8000 rev, 6500 GP
        assertThat(after.kpis().monthlyCompletedOrderCount() - before.kpis().monthlyCompletedOrderCount()).isEqualTo(2);
        assertThat(after.kpis().monthlyRevenue().subtract(before.kpis().monthlyRevenue()))
                .isEqualByComparingTo("8000.00");
        assertThat(after.kpis().monthlyGrossProfit().subtract(before.kpis().monthlyGrossProfit()))
                .isEqualByComparingTo("6500.00");

        // Last 30 days trend: 30 continuous Taiwan dates from 2026-11-17 to 2026-12-16
        assertThat(after.dailySalesTrend()).hasSize(30);
        assertThat(after.dailySalesTrend().get(0).date()).isEqualTo(LocalDate.of(2026, 11, 17));
        assertThat(after.dailySalesTrend().get(29).date()).isEqualTo(LocalDate.of(2026, 12, 16));

        DailySalesTrendPoint dec16Point = after.dailySalesTrend().stream()
                .filter(p -> p.date().equals(LocalDate.of(2026, 12, 16)))
                .findFirst()
                .orElseThrow();
        assertThat(dec16Point.revenue()).isGreaterThanOrEqualTo(new BigDecimal("3000.00"));
        assertThat(dec16Point.grossProfit()).isGreaterThanOrEqualTo(new BigDecimal("2500.00"));

        DailySalesTrendPoint nov30Point = after.dailySalesTrend().stream()
                .filter(p -> p.date().equals(LocalDate.of(2026, 11, 30)))
                .findFirst()
                .orElseThrow();
        assertThat(nov30Point.revenue()).isGreaterThanOrEqualTo(new BigDecimal("600.00"));

        // Top 10 SKUs strictly ordered by NET quantity: skuC (net=6: 5+1) MUST rank above skuA (gross=10, returned=8, net=2)!
        List<TopSellingSkuResponse> topSkus = after.topSellingSkus();
        int idxC = -1;
        int idxA = -1;
        for (int i = 0; i < topSkus.size(); i++) {
            if (skuC.equals(topSkus.get(i).skuId())) {
                idxC = i;
                assertThat(topSkus.get(i).grossQuantity()).isEqualTo(6);
                assertThat(topSkus.get(i).returnedQuantity()).isEqualTo(0);
                assertThat(topSkus.get(i).netQuantity()).isEqualTo(6);
            }
            if (skuA.equals(topSkus.get(i).skuId())) {
                idxA = i;
                assertThat(topSkus.get(i).grossQuantity()).isEqualTo(10);
                assertThat(topSkus.get(i).returnedQuantity()).isEqualTo(8);
                assertThat(topSkus.get(i).netQuantity()).isEqualTo(2);
            }
        }
        assertThat(idxC).isGreaterThanOrEqualTo(0);
        assertThat(idxA).isGreaterThanOrEqualTo(0);
        assertThat(idxC).isLessThan(idxA);
    }

    @Test
    @Transactional
    @DisplayName("Phase 3 REST Endpoints（JWT + MockMvc）：欄位對照、Multipart 匯入（成功與 422 結構）、訂單、銷退驗收與儀表板")
    void phase3RestEndpointsShouldWorkWithJwt() throws Exception {
        SpuResponse spu = createTwoSkuSpu("SPU-P3-API", "P3API-BLK-M", "P3API-OAT-F");
        Long skuId = spu.skus().get(0).id();
        addOpeningStock(skuId, 5, new BigDecimal("120.0000"));
        mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest("40001_1", "API上衣", "黑/M", skuId));

        // 1. GET /api/v1/shopee/column-mappings
        mockMvc.perform(get("/api/v1/shopee/column-mappings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(19));

        // 2. POST /api/v1/shopee/import -> 422 structured BatchImportValidationException payload
        byte[] unboundXlsx = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-API-UNB", "已完成", "2026-12-15 10:00", "2026-12-16 10:00",
                        "99900", "1", "未綁定商品", "黑/M", 1, 0, 500,
                        500, 60, 0, 0, 20, 10, 5, 0)
        ));
        MockMultipartFile unboundFile = new MockMultipartFile(
                "file", "unbound.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", unboundXlsx);

        mockMvc.perform(multipart("/api/v1/shopee/import")
                        .file(unboundFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("SHOPEE_IMPORT_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details.phase").value("PHASE_1_UNBOUND_SKU"))
                .andExpect(jsonPath("$.error.details.unboundMappings[0].shopeeItemModelCode").value("99900_1"));

        // 3. POST /api/v1/shopee/import -> 200 OK (completed with 1 return)
        byte[] validXlsx = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-API-OK1", "已完成", "2026-12-15 10:00", "2026-12-16 10:00",
                        "40001", "1", "API上衣", "黑/M", 2, 1, 400,
                        800, 60, 0, 10, 30, 15, 5, 0)
        ));
        MockMultipartFile validFile = new MockMultipartFile(
                "file", "valid.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", validXlsx);

        mockMvc.perform(multipart("/api/v1/shopee/import")
                        .file(validFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.createdOrders").value(1))
                .andExpect(jsonPath("$.data.salesReturnsCreated").value(1));

        // 4. GET /api/v1/sales-orders & GET /api/v1/sales-orders/{orderId}
        Long orderId = salesOrderService.listSalesOrders(null, "ORD-API-OK1", null, null, 1, 10)
                .items().get(0).id();

        mockMvc.perform(get("/api/v1/sales-orders")
                        .param("platformOrderNo", "ORD-API-OK1")
                        .param("status", "COMPLETED")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].grossProfit").value(500.00));

        mockMvc.perform(get("/api/v1/sales-orders/{orderId}", orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.platformOrderNo").value("ORD-API-OK1"))
                .andExpect(jsonPath("$.data.totalCogs").value(240.00))
                .andExpect(jsonPath("$.data.salesReturns.length()").value(1));

        // 5. GET /api/v1/sales-returns & POST /api/v1/sales-returns/{returnId}/inspect (all defective -> PENDING_SUPPLIER_RETURN)
        SalesReturnResponse sr = salesReturnService.listSalesReturns(
                SalesReturnStatus.PENDING_INSPECTION, "ORD-API-OK1", null, null, 1, 10).items().get(0);
        Long srItemId = sr.items().get(0).id();

        mockMvc.perform(get("/api/v1/sales-returns")
                        .param("status", "PENDING_INSPECTION")
                        .param("keyword", "ORD-API-OK1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        String inspectJson = """
                {
                  "items": [
                    {
                      "itemId": %d,
                      "goodQty": 0,
                      "defectiveQty": 1,
                      "defectiveDisposition": "PENDING_SUPPLIER_RETURN"
                    }
                  ],
                  "note": "整件瑕疵待退廠商"
                }
                """.formatted(srItemId);

        mockMvc.perform(post("/api/v1/sales-returns/{returnId}/inspect", sr.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(inspectJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.totalDefectiveQty").value(1));

        // Defective return did NOT re-add to on_hand (5 - 2 = 3)
        assertThat(skuInventoryMapper.findBySkuId(skuId).orElseThrow().getOnHand()).isEqualTo(3);

        // 6. GET /api/v1/dashboard/summary
        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.dailySalesTrend.length()").value(30))
                .andExpect(jsonPath("$.data.kpis.shortageSkuCount").isNumber());

        // 7. PUT /api/v1/shopee/column-mappings -> 400 when missing required
        mockMvc.perform(put("/api/v1/shopee/column-mappings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mappings\":[{\"systemFieldKey\":\"ORDER_NO\",\"excelHeaderName\":\"訂單編號\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MISSING_REQUIRED_COLUMN_MAPPING"));
    }

    private byte[] encryptXlsx(byte[] plainXlsx, String password) throws Exception {
        try (POIFSFileSystem fs = new POIFSFileSystem()) {
            EncryptionInfo info = new EncryptionInfo(EncryptionMode.agile);
            Encryptor encryptor = info.getEncryptor();
            encryptor.confirmPassword(password);
            try (OPCPackage opc = OPCPackage.open(new ByteArrayInputStream(plainXlsx));
                 OutputStream os = encryptor.getDataStream(fs)) {
                opc.save(os);
            }
            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                fs.writeFilesystem(out);
                return out.toByteArray();
            }
        }
    }

    @Test
    @Transactional
    @DisplayName("SIT2-001: 加密 .xlsx 支援選填密碼解密與友善中文錯誤（不洩漏 POI 內部訊息）")
    void testEncryptedExcelPasswordProtection() throws Exception {
        SpuResponse spu = createTwoSkuSpu("P3-ENC-SPU", "P3-ENC-SKU-1", "P3-ENC-SKU-2");
        Long skuId = spu.skus().get(0).id();
        addOpeningStock(skuId, 5, new BigDecimal("100.0000"));
        mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest(
                "ENCITEM_1", "加密測試商品", "黑M", skuId));

        byte[] plainXlsx = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-ENC-001", "已完成", "2026-12-02 10:00", "2026-12-03 10:00",
                        "ENCITEM", "1", "加密測試商品", "黑M",
                        1, 0, "500.00", "500.00", "60.00", "0", "0", "20.00", "0", "10.00", "0")
        ));
        String testSecret = "TestPass#2026";
        byte[] encryptedXlsx = encryptXlsx(plainXlsx, testSecret);

        // 1. No password -> 400 EXCEL_PASSWORD_REQUIRED
        MockMultipartFile noPwdFile = new MockMultipartFile(
                "file", "encrypted.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                encryptedXlsx);
        mockMvc.perform(multipart("/api/v1/shopee/import")
                        .file(noPwdFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("EXCEL_PASSWORD_REQUIRED"))
                .andExpect(jsonPath("$.error.message").value("此報表檔案已加密，請輸入報表密碼後重新上傳"));

        // 2. Wrong password -> 400 EXCEL_PASSWORD_INCORRECT
        MockMultipartFile wrongPwdFile = new MockMultipartFile(
                "file", "encrypted.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                encryptedXlsx);
        mockMvc.perform(multipart("/api/v1/shopee/import")
                        .file(wrongPwdFile)
                        .param("password", "WrongPass999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("EXCEL_PASSWORD_INCORRECT"))
                .andExpect(jsonPath("$.error.message").value("報表密碼錯誤，請確認密碼後重試"));

        // 3. Correct password -> 200 OK & order created
        MockMultipartFile okPwdFile = new MockMultipartFile(
                "file", "encrypted.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                encryptedXlsx);
        mockMvc.perform(multipart("/api/v1/shopee/import")
                        .file(okPwdFile)
                        .param("password", testSecret)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalProcessedOrders").value(1))
                .andExpect(jsonPath("$.data.createdOrders").value(1))
                .andExpect(jsonPath("$.data.manualReviewOrders.length()").value(0));

        assertThat(skuInventoryMapper.findBySkuId(skuId).orElseThrow().getOnHand()).isEqualTo(4);

        // 4. Corrupted non-xlsx file -> 400 INVALID_EXCEL_FILE without raw POI English message
        MockMultipartFile corruptedFile = new MockMultipartFile(
                "file", "corrupted.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "not-a-valid-excel-binary".getBytes());
        mockMvc.perform(multipart("/api/v1/shopee/import")
                        .file(corruptedFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_EXCEL_FILE"))
                .andExpect(jsonPath("$.error.message").value("無法讀取上傳的 .xlsx 檔案，請確認檔案格式正確"));
    }

    @Test
    @Transactional
    @DisplayName("SIT2-002: 已完成(鑑賞期內) 映射為 COMPLETED、不誤建銷退單，並回傳人工核對提醒清單")
    void testCompletedInReviewStatusAndManualReviewReminder() throws Exception {
        SpuResponse spu = createTwoSkuSpu("P3-REV-SPU", "P3-REV-SKU-1", "P3-REV-SKU-2");
        Long skuId = spu.skus().get(0).id();
        addOpeningStock(skuId, 10, new BigDecimal("100.0000"));
        mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest(
                "REVITEM_1", "鑑賞期測試商品", "黑M", skuId));

        // 退貨數量為空白 (null)，但狀態為「已完成(鑑賞期內)」且退貨運費 = 60.00
        byte[] reviewXlsx = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-REV-001", "已完成(鑑賞期內)", "2026-12-02 10:00", "2026-12-03 10:00",
                        "REVITEM", "1", "鑑賞期測試商品", "黑M",
                        1, null, "500.00", "500.00", "60.00", "0", "0", "20.00", "0", "10.00", "60.00")
        ));

        MockMultipartFile reviewFile = new MockMultipartFile(
                "file", "review.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                reviewXlsx);
        mockMvc.perform(multipart("/api/v1/shopee/import")
                        .file(reviewFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalProcessedOrders").value(1))
                .andExpect(jsonPath("$.data.createdOrders").value(1))
                .andExpect(jsonPath("$.data.salesReturnsCreated").value(0))
                .andExpect(jsonPath("$.data.manualReviewOrders.length()").value(1))
                .andExpect(jsonPath("$.data.manualReviewOrders[0].platformOrderNo").value("ORD-REV-001"));

        // Verify persisted as COMPLETED with 0 sales returns
        SalesOrderSummaryResponse summary = salesOrderService
                .listSalesOrders(SalesOrderStatus.COMPLETED, "ORD-REV-001", null, null, 1, 10)
                .items().get(0);
        assertThat(summary.status()).isEqualTo(SalesOrderStatus.COMPLETED.name());
        assertThat(summary.totalReturnedQuantity()).isEqualTo(0);

        SalesOrderDetailResponse detail = salesOrderService.getSalesOrderDetail(summary.id());
        assertThat(detail.salesReturns()).isEmpty();
        assertThat(skuInventoryMapper.findBySkuId(skuId).orElseThrow().getOnHand()).isEqualTo(9);

        // Re-importing same order once transitioned to 「已完成」 must remain idempotent (COMPLETED -> COMPLETED)
        byte[] finalizedXlsx = buildXlsx(DEFAULT_HEADERS, List.of(
                shopeeRow("ORD-REV-001", "已完成", "2026-12-02 10:00", "2026-12-03 10:00",
                        "REVITEM", "1", "鑑賞期測試商品", "黑M",
                        1, null, "500.00", "500.00", "60.00", "0", "0", "20.00", "0", "10.00", "60.00")
        ));
        ShopeeImportSummaryResponse reimportSummary = shopeeImportService.importShopeeExcel(
                new ByteArrayInputStream(finalizedXlsx), operatorId);
        assertThat(reimportSummary.skippedOrders()).isEqualTo(1);
        assertThat(reimportSummary.salesReturnsCreated()).isEqualTo(0);
        assertThat(reimportSummary.manualReviewOrders()).hasSize(1);
        assertThat(skuInventoryMapper.findBySkuId(skuId).orElseThrow().getOnHand()).isEqualTo(9);
    }
}
