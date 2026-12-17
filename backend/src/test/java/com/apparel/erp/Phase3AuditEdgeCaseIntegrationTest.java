package com.apparel.erp;

import com.apparel.erp.auth.domain.User;
import com.apparel.erp.auth.mapper.UserMapper;
import com.apparel.erp.catalog.dto.CreateShopeeSkuMappingRequest;
import com.apparel.erp.catalog.dto.CreateSkuItemRequest;
import com.apparel.erp.catalog.dto.CreateSupplierRequest;
import com.apparel.erp.catalog.dto.SpuBatchMatrixRequest;
import com.apparel.erp.catalog.dto.SpuResponse;
import com.apparel.erp.catalog.dto.SupplierResponse;
import com.apparel.erp.catalog.service.MappingService;
import com.apparel.erp.catalog.service.SpuService;
import com.apparel.erp.catalog.service.SupplierService;
import com.apparel.erp.common.exception.BatchImportValidationException;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.inventory.domain.AdjustmentReasonType;
import com.apparel.erp.inventory.domain.SkuInventory;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentItemRequest;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentRequest;
import com.apparel.erp.inventory.mapper.SkuInventoryMapper;
import com.apparel.erp.inventory.service.InventoryAdjustmentService;
import com.apparel.erp.purchasing.dto.CreatePurchaseOrderItemRequest;
import com.apparel.erp.purchasing.dto.CreatePurchaseOrderRequest;
import com.apparel.erp.purchasing.service.PurchaseOrderService;
import com.apparel.erp.sales.domain.DefectiveDisposition;
import com.apparel.erp.sales.domain.SalesOrder;
import com.apparel.erp.sales.domain.SalesOrderStatus;
import com.apparel.erp.sales.domain.SalesReturnStatus;
import com.apparel.erp.sales.dto.InspectSalesReturnItemRequest;
import com.apparel.erp.sales.dto.InspectSalesReturnRequest;
import com.apparel.erp.sales.dto.SalesOrderDetailResponse;
import com.apparel.erp.sales.dto.SalesReturnItemResponse;
import com.apparel.erp.sales.dto.SalesReturnResponse;
import com.apparel.erp.sales.dto.ShopeeImportSummaryResponse;
import com.apparel.erp.sales.mapper.SalesOrderMapper;
import com.apparel.erp.sales.service.SalesOrderService;
import com.apparel.erp.sales.service.SalesReturnService;
import com.apparel.erp.sales.service.ShopeeImportPhase2Executor;
import com.apparel.erp.sales.service.ShopeeImportService;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class Phase3AuditEdgeCaseIntegrationTest {

    private static final List<String> DEFAULT_HEADERS = List.of(
            "訂單編號", "訂單狀態", "訂單成立日期", "訂單完成時間",
            "商品ID", "規格ID", "商品名稱", "商品選項名稱",
            "數量", "退貨數量", "商品活動價格",
            "商品總價", "買家支付運費", "賣家負擔優惠券", "賣家負擔蝦幣回饋券",
            "成交手續費", "其他服務費", "金流與系統處理費", "退貨運費"
    );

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
    private SalesOrderMapper salesOrderMapper;

    @Autowired
    private InventoryAdjustmentService inventoryAdjustmentService;

    @Autowired
    private PurchaseOrderService purchaseOrderService;

    @Autowired
    private ShopeeImportService shopeeImportService;

    @Autowired
    private SalesOrderService salesOrderService;

    @Autowired
    private SalesReturnService salesReturnService;

    private Long operatorId;

    @BeforeEach
    void setUp() {
        User admin = userMapper.findByUsername("testadmin")
                .orElseThrow(() -> new IllegalStateException("AdminInitializer should have created testadmin"));
        operatorId = admin.getId();
    }

    private SpuResponse createTwoSkuSpu(String spuCode, String skuCode1, String skuCode2) {
        return spuService.createSpuBatchMatrix(new SpuBatchMatrixRequest(
                spuCode,
                "Phase3 QA 稽核商品 " + spuCode,
                "上衣",
                "Phase 3 高風險邊界測試商品",
                List.of(
                        new CreateSkuItemRequest(skuCode1, "黑色", "M", new BigDecimal("590.00")),
                        new CreateSkuItemRequest(skuCode2, "白色", "L", new BigDecimal("690.00"))
                )
        ));
    }

    private void addOpeningStock(Long skuId, int qty, BigDecimal unitCost) {
        inventoryAdjustmentService.createAndPostAdjustment(new CreateInventoryAdjustmentRequest(
                AdjustmentReasonType.SURPLUS,
                OffsetDateTime.of(2026, 12, 1, 2, 0, 0, 0, ZoneOffset.UTC),
                "Phase3 QA 期初開帳",
                List.of(new CreateInventoryAdjustmentItemRequest(skuId, qty, unitCost, "期初"))
        ), operatorId);
    }

    private byte[] buildXlsx(List<List<Object>> rows) throws IOException {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("orders");
            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < DEFAULT_HEADERS.size(); c++) {
                headerRow.createCell(c).setCellValue(DEFAULT_HEADERS.get(c));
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
    @DisplayName("高風險邊界 1：全瑕疵品驗收（good_qty 全為 0）不觸發空集合 IN ()、庫存與流水零異動且正常結案")
    void allDefectiveInspectionShouldSkipInventoryLockAndKeepStockAndLedgerUnchanged() throws IOException {
        SpuResponse spu = createTwoSkuSpu("SPU-QA3-ALLDEF", "QA3DEF-BLK-M", "QA3DEF-WHT-L");
        Long sku1Id = spu.skus().get(0).id();
        Long sku2Id = spu.skus().get(1).id();

        addOpeningStock(sku1Id, 10, new BigDecimal("110.0000"));
        addOpeningStock(sku2Id, 8, new BigDecimal("220.0000"));

        mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest("81001_1", "全瑕疵測試A", "黑/M", sku1Id));
        mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest("81002_1", "全瑕疵測試B", "白/L", sku2Id));

        // Import a multi-item COMPLETED order where BOTH SKUs have returned_quantity > 0
        byte[] xlsx = buildXlsx(List.of(
                shopeeRow("ORD-QA3-ALLDEF", "已完成", "2026-12-10 10:00", "2026-12-12 10:00",
                        "81001", "1", "全瑕疵測試A", "黑/M", 3, 2, 500,
                        2700, 60, 0, 0, 80, 40, 20, 60),
                shopeeRow("ORD-QA3-ALLDEF", "已完成", "2026-12-10 10:00", "2026-12-12 10:00",
                        "81002", "1", "全瑕疵測試B", "白/L", 2, 1, 600,
                        2700, 60, 0, 0, 80, 40, 20, 60)
        ));
        ShopeeImportSummaryResponse importRes = shopeeImportService.importShopeeExcel(
                new ByteArrayInputStream(xlsx), operatorId);
        assertThat(importRes.salesReturnsCreated()).isEqualTo(1);

        SalesReturnResponse pendingReturn = salesReturnService.listSalesReturns(
                SalesReturnStatus.PENDING_INSPECTION, "ORD-QA3-ALLDEF", null, null, 1, 10).items().get(0);
        assertThat(pendingReturn.items()).hasSize(2);

        SalesReturnItemResponse item1 = pendingReturn.items().stream()
                .filter(i -> sku1Id.equals(i.skuId())).findFirst().orElseThrow();
        SalesReturnItemResponse item2 = pendingReturn.items().stream()
                .filter(i -> sku2Id.equals(i.skuId())).findFirst().orElseThrow();

        // Snapshot inventory & ledger counts BEFORE inspection
        SkuInventory inv1Before = skuInventoryMapper.findBySkuId(sku1Id).orElseThrow();
        SkuInventory inv2Before = skuInventoryMapper.findBySkuId(sku2Id).orElseThrow();
        assertThat(inv1Before.getOnHand()).isEqualTo(7); // 10 - 3
        assertThat(inv2Before.getOnHand()).isEqualTo(6); // 8 - 2

        Integer ledgerCountBefore = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.inventory_ledger WHERE sku_id IN (?, ?)",
                Integer.class, sku1Id, sku2Id);

        // Service-layer negative quantity guardrail (even when bypassing Controller @Valid)
        assertThatThrownBy(() -> salesReturnService.inspectSalesReturn(
                pendingReturn.id(),
                new InspectSalesReturnRequest(
                        List.of(
                                new InspectSalesReturnItemRequest(item1.id(), -1, 3, DefectiveDisposition.SCRAP),
                                new InspectSalesReturnItemRequest(item2.id(), 0, 1, DefectiveDisposition.PENDING_SUPPLIER_RETURN)
                        ),
                        "負數防呆測試"),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(be.getCode()).isEqualTo("INVALID_INSPECTION_QUANTITY");
                });

        // Inspect ALL items as 100% defective (good_qty = 0 across ALL items -> goodSkuIdSet is EMPTY!)
        SalesReturnResponse inspected = salesReturnService.inspectSalesReturn(
                pendingReturn.id(),
                new InspectSalesReturnRequest(
                        List.of(
                                new InspectSalesReturnItemRequest(item1.id(), 0, item1.returnQty(), DefectiveDisposition.SCRAP),
                                new InspectSalesReturnItemRequest(item2.id(), 0, item2.returnQty(), DefectiveDisposition.PENDING_SUPPLIER_RETURN)
                        ),
                        "全數瑕疵：品項1報廢、品項2待退廠商"),
                operatorId);

        // 1. Sales return completed properly
        assertThat(inspected.status()).isEqualTo("COMPLETED");
        assertThat(inspected.inspectedAt()).isNotNull();
        assertThat(inspected.inspectedBy()).isEqualTo(operatorId);
        assertThat(inspected.totalGoodQty()).isEqualTo(0);
        assertThat(inspected.totalDefectiveQty()).isEqualTo(3);
        assertThat(inspected.items()).allSatisfy(it -> assertThat(it.goodQty()).isEqualTo(0));
        assertThat(inspected.items()).anyMatch(it -> it.id().equals(item1.id())
                && "SCRAP".equals(it.defectiveDisposition()));
        assertThat(inspected.items()).anyMatch(it -> it.id().equals(item2.id())
                && "PENDING_SUPPLIER_RETURN".equals(it.defectiveDisposition()));

        // 2. Inventories completely untouched
        SkuInventory inv1After = skuInventoryMapper.findBySkuId(sku1Id).orElseThrow();
        SkuInventory inv2After = skuInventoryMapper.findBySkuId(sku2Id).orElseThrow();
        assertThat(inv1After.getOnHand()).isEqualTo(7);
        assertThat(inv1After.getReserved()).isEqualTo(0);
        assertThat(inv1After.getAvgUnitCost()).isEqualByComparingTo("110.0000");
        assertThat(inv2After.getOnHand()).isEqualTo(6);
        assertThat(inv2After.getReserved()).isEqualTo(0);
        assertThat(inv2After.getAvgUnitCost()).isEqualByComparingTo("220.0000");

        // 3. ZERO new inventory_ledger entries written
        Integer ledgerCountAfter = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.inventory_ledger WHERE sku_id IN (?, ?)",
                Integer.class, sku1Id, sku2Id);
        assertThat(ledgerCountAfter).isEqualTo(ledgerCountBefore);

        Integer salesReturnLedgerCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.inventory_ledger WHERE reference_type = N'SALES_RETURN' AND reference_id = ?",
                Integer.class, pendingReturn.id());
        assertThat(salesReturnLedgerCount).isEqualTo(0);
    }

    @Test
    @DisplayName("高風險邊界 2：同批兩筆 COMPLETED 訂單搶購同一 SKU（單筆皆夠、合計缺貨）精準抓出第二筆缺貨並整批 Rollback")
    void concurrentOrdersCompetingForSameSkuInSameBatchShouldCatchCumulativeShortageAndRollbackAll() throws IOException {
        // Non-@Transactional test so Phase 2 executes a REAL SQL Server transaction & rollback
        String suffix = String.valueOf(System.nanoTime() % 1_000_000L);
        SpuResponse spu = createTwoSkuSpu("SPU-QA3-CMP-" + suffix, "CMP-A-" + suffix, "CMP-B-" + suffix);
        Long skuId = spu.skus().get(0).id();
        Long unusedSkuId = spu.skus().get(1).id();

        try {
            // Opening on_hand = 5 @ 120.0000
            addOpeningStock(skuId, 5, new BigDecimal("120.0000"));

            String itemId = "82001";
            String shopeeCode = itemId + "_" + suffix;
            mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest(
                    shopeeCode, "熱賣搶購款", "黑/M", skuId));

            String ord1 = "ORD-QA3-CMP1-" + suffix;
            String ord2 = "ORD-QA3-CMP2-" + suffix;

            // Both orders individually fit in on_hand=5 (3 <= 5 and 4 <= 5),
            // but cumulative demand is 3 + 4 = 7 > 5!
            // ord1 also has returned_quantity=1 to verify even auto-created sales_returns are rolled back.
            byte[] xlsx = buildXlsx(List.of(
                    shopeeRow(ord1, "已完成", "2026-12-14 10:00", "2026-12-15 10:00",
                            itemId, suffix, "熱賣搶購款", "黑/M", 3, 1, 500,
                            1500, 60, 0, 0, 50, 25, 10, 0),
                    shopeeRow(ord2, "已完成", "2026-12-14 11:00", "2026-12-15 11:00",
                            itemId, suffix, "熱賣搶購款", "黑/M", 4, 0, 500,
                            2000, 60, 0, 0, 60, 30, 15, 0)
            ));

            assertThatThrownBy(() -> shopeeImportService.importShopeeExcel(
                    new ByteArrayInputStream(xlsx), operatorId))
                    .isInstanceOf(BatchImportValidationException.class)
                    .satisfies(ex -> {
                        BatchImportValidationException biv = (BatchImportValidationException) ex;
                        assertThat(biv.getPhase()).isEqualTo(ShopeeImportPhase2Executor.PHASE_2_INSUFFICIENT_STOCK);
                        assertThat(biv.getStockShortages()).hasSize(1);
                        BatchImportValidationException.StockShortageError err = biv.getStockShortages().get(0);
                        assertThat(err.platformOrderNo()).isEqualTo(ord2);
                        assertThat(err.internalSkuCode()).isEqualTo("CMP-A-" + suffix);
                        assertThat(err.requiredQty()).isEqualTo(4);
                        assertThat(err.currentOnHand()).isEqualTo(2); // 5 - 3 = 2 left after ord1 in memory
                        assertThat(err.shortageQty()).isEqualTo(2);   // 4 - 2 = 2
                    });

            // Verify REAL SQL Server full rollback: NEITHER ord1 NOR ord2 was written!
            Integer orderCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM dbo.sales_orders WHERE platform_order_no IN (?, ?)",
                    Integer.class, ord1, ord2);
            assertThat(orderCount).isEqualTo(0);

            Integer returnCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM dbo.sales_returns sr " +
                            "INNER JOIN dbo.sales_orders so ON so.id = sr.sales_order_id " +
                            "WHERE so.platform_order_no IN (?, ?)",
                    Integer.class, ord1, ord2);
            assertThat(returnCount).isEqualTo(0);

            Integer salesLedgerCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM dbo.inventory_ledger WHERE sku_id = ? AND reference_type = N'SALES_ORDER'",
                    Integer.class, skuId);
            assertThat(salesLedgerCount).isEqualTo(0);

            SkuInventory invAfter = skuInventoryMapper.findBySkuId(skuId).orElseThrow();
            assertThat(invAfter.getOnHand()).isEqualTo(5);
            assertThat(invAfter.getReserved()).isEqualTo(0);
            assertThat(invAfter.getAvgUnitCost()).isEqualByComparingTo("120.0000");
        } finally {
            jdbcTemplate.update("DELETE FROM dbo.shopee_sku_mappings WHERE sku_id IN (?, ?)", skuId, unusedSkuId);
            jdbcTemplate.update("DELETE FROM dbo.inventory_ledger WHERE sku_id IN (?, ?)", skuId, unusedSkuId);
            List<Long> adjIds = jdbcTemplate.queryForList(
                    "SELECT DISTINCT adjustment_id FROM dbo.inventory_adjustment_items WHERE sku_id IN (?, ?)",
                    Long.class, skuId, unusedSkuId);
            jdbcTemplate.update("DELETE FROM dbo.inventory_adjustment_items WHERE sku_id IN (?, ?)", skuId, unusedSkuId);
            for (Long adjId : adjIds) {
                jdbcTemplate.update("DELETE FROM dbo.inventory_adjustments WHERE id = ?", adjId);
            }
            jdbcTemplate.update("DELETE FROM dbo.sku_inventories WHERE sku_id IN (?, ?)", skuId, unusedSkuId);
            jdbcTemplate.update("DELETE FROM dbo.skus WHERE id IN (?, ?)", skuId, unusedSkuId);
            jdbcTemplate.update("DELETE FROM dbo.spus WHERE id = ?", spu.id());
        }
    }

    @Test
    @Transactional
    @DisplayName("高風險邊界 3：歷史 COMPLETED 訂單重匯（含/不含退貨增量）絕不回溯重算成本毛利，新銷退單必取原快照成本")
    void reimportingCompletedOrderAfterAvgCostChangeShouldNeverRecalculateCogsAndShouldUseOriginalSnapshotForReturns()
            throws IOException {
        SpuResponse spu = createTwoSkuSpu("SPU-QA3-HIST", "HIST-BLK-M", "HIST-WHT-L");
        Long skuId = spu.skus().get(0).id();

        // Opening stock: 10 @ 100.0000
        addOpeningStock(skuId, 10, new BigDecimal("100.0000"));
        mappingService.createShopeeSkuMapping(new CreateShopeeSkuMappingRequest("83001_1", "歷史成本鎖定款", "黑/M", skuId));

        // Step 1: Initial COMPLETED import (qty=4, ret=0)
        // productTotal=2000, buyerShip=60 (excluded), voucher=50, coin=30, tx=80, service=40, pay=20, retShip=0
        // totalCogs = 4 * 100.0000 = 400.00
        // grossProfit = 2000 - 50 - 30 - 80 - 40 - 20 - 0 - 400 = 1380.00
        byte[] initialXlsx = buildXlsx(List.of(
                shopeeRow("ORD-QA3-HIST-1", "已完成", "2026-12-05 10:00", "2026-12-08 14:00:00",
                        "83001", "1", "歷史成本鎖定款", "黑/M", 4, 0, 500,
                        2000, 60, 50, 30, 80, 40, 20, 0)
        ));
        ShopeeImportSummaryResponse s1 = shopeeImportService.importShopeeExcel(
                new ByteArrayInputStream(initialXlsx), operatorId);
        assertThat(s1.createdOrders()).isEqualTo(1);
        assertThat(s1.salesReturnsCreated()).isEqualTo(0);

        Long orderId = salesOrderService.listSalesOrders(SalesOrderStatus.COMPLETED, "ORD-QA3-HIST-1", null, null, 1, 10)
                .items().get(0).id();
        SalesOrderDetailResponse beforePo = salesOrderService.getSalesOrderDetail(orderId);
        assertThat(beforePo.items().get(0).unitCostSnapshot()).isEqualByComparingTo("100.0000");
        assertThat(beforePo.totalCogs()).isEqualByComparingTo("400.00");
        assertThat(beforePo.grossProfit()).isEqualByComparingTo("1380.00");

        // Verify Layer 2 pessimistic lock query works on real SQL Server & returns ordered results
        List<SalesOrder> lockedOrders = salesOrderMapper.selectByPlatformOrderNosForUpdate(List.of("ORD-QA3-HIST-1"));
        assertThat(lockedOrders).hasSize(1);
        assertThat(lockedOrders.get(0).getStatus()).isEqualTo("COMPLETED");

        // Step 2: Subsequent high-cost purchase changes SKU avg_unit_cost drastically!
        // Remaining on_hand=6 @ 100.0000 + PO 6 @ 500.0000 => on_hand=12, avg_unit_cost=300.0000
        SupplierResponse sup = supplierService.createSupplier(new CreateSupplierRequest(
                "SUP-QA3-HIST", "高價補貨廠商", null, null, null, null));
        purchaseOrderService.createAndPostPurchaseOrder(new CreatePurchaseOrderRequest(
                sup.id(), OffsetDateTime.of(2026, 12, 10, 2, 0, 0, 0, ZoneOffset.UTC), "高價補貨改變均價",
                List.of(new CreatePurchaseOrderItemRequest(skuId, "SH-01", 6, new BigDecimal("500.0000")))
        ), operatorId);
        SkuInventory invAfterPo = skuInventoryMapper.findBySkuId(skuId).orElseThrow();
        assertThat(invAfterPo.getOnHand()).isEqualTo(12);
        assertThat(invAfterPo.getAvgUnitCost()).isEqualByComparingTo("300.0000");

        // Step 3: Re-import SAME COMPLETED order WITHOUT return delta (even with altered fees in Excel!)
        byte[] reimportNoDeltaXlsx = buildXlsx(List.of(
                shopeeRow("ORD-QA3-HIST-1", "已完成", "2026-12-05 10:00", "2026-12-08 14:00:00",
                        "83001", "1", "歷史成本鎖定款", "黑/M", 4, 0, 500,
                        2000, 120, 999, 999, 999, 999, 999, 999)
        ));
        ShopeeImportSummaryResponse s2 = shopeeImportService.importShopeeExcel(
                new ByteArrayInputStream(reimportNoDeltaXlsx), operatorId);
        assertThat(s2.skippedOrders()).isEqualTo(1);
        assertThat(s2.updatedOrders()).isEqualTo(0);
        assertThat(s2.salesReturnsCreated()).isEqualTo(0);

        SalesOrderDetailResponse afterNoDelta = salesOrderService.getSalesOrderDetail(orderId);
        assertThat(afterNoDelta.items().get(0).unitCostSnapshot()).isEqualByComparingTo("100.0000");
        assertThat(afterNoDelta.totalCogs()).isEqualByComparingTo("400.00");
        assertThat(afterNoDelta.grossProfit()).isEqualByComparingTo("1380.00");
        assertThat(afterNoDelta.transactionFee()).isEqualByComparingTo("80.00");

        // Step 4: Re-import SAME COMPLETED order WITH return delta (returned_quantity: 0 -> 2, and altered fees)
        byte[] reimportWithDeltaXlsx = buildXlsx(List.of(
                shopeeRow("ORD-QA3-HIST-1", "已完成", "2026-12-05 10:00", "2026-12-08 14:00:00",
                        "83001", "1", "歷史成本鎖定款", "黑/M", 4, 2, 500,
                        2000, 120, 999, 999, 999, 999, 999, 999)
        ));
        ShopeeImportSummaryResponse s3 = shopeeImportService.importShopeeExcel(
                new ByteArrayInputStream(reimportWithDeltaXlsx), operatorId);
        assertThat(s3.updatedOrders()).isEqualTo(1);
        assertThat(s3.salesReturnsCreated()).isEqualTo(1);

        // Original order's unit_cost_snapshot, total_cogs, gross_profit, and fees MUST remain strictly frozen!
        SalesOrderDetailResponse afterWithDelta = salesOrderService.getSalesOrderDetail(orderId);
        assertThat(afterWithDelta.items().get(0).returnedQuantity()).isEqualTo(2);
        assertThat(afterWithDelta.items().get(0).unitCostSnapshot()).isEqualByComparingTo("100.0000");
        assertThat(afterWithDelta.totalCogs()).isEqualByComparingTo("400.00");
        assertThat(afterWithDelta.grossProfit()).isEqualByComparingTo("1380.00");
        assertThat(afterWithDelta.transactionFee()).isEqualByComparingTo("80.00");

        // Newly auto-created sales return MUST capture original snapshot 100.0000, NOT current avg_unit_cost 300.0000!
        assertThat(afterWithDelta.salesReturns()).hasSize(1);
        SalesReturnResponse createdReturn = afterWithDelta.salesReturns().get(0);
        assertThat(createdReturn.status()).isEqualTo("PENDING_INSPECTION");
        assertThat(createdReturn.items()).hasSize(1);
        assertThat(createdReturn.items().get(0).returnQty()).isEqualTo(2);
        assertThat(createdReturn.items().get(0).originalUnitCost()).isEqualByComparingTo("100.0000");

        // Inspect all 2 items as GOOD -> must re-enter at 100.0000:
        // (12 * 300.0000 + 2 * 100.0000) / 14 = 3800 / 14 = 271.4286 (HALF_UP)
        salesReturnService.inspectSalesReturn(
                createdReturn.id(),
                new InspectSalesReturnRequest(
                        List.of(new InspectSalesReturnItemRequest(
                                createdReturn.items().get(0).id(), 2, 0, null)),
                        "全數良品依原銷售成本 100 回沖"),
                operatorId);

        SkuInventory invAfterReturn = skuInventoryMapper.findBySkuId(skuId).orElseThrow();
        assertThat(invAfterReturn.getOnHand()).isEqualTo(14);
        assertThat(invAfterReturn.getAvgUnitCost()).isEqualByComparingTo("271.4286");

        // Re-verify historical order COGS & gross profit still completely untouched
        SalesOrderDetailResponse finalOrder = salesOrderService.getSalesOrderDetail(orderId);
        assertThat(finalOrder.totalCogs()).isEqualByComparingTo("400.00");
        assertThat(finalOrder.grossProfit()).isEqualByComparingTo("1380.00");
    }
}
