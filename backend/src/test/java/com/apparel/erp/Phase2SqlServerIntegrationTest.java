package com.apparel.erp;

import com.apparel.erp.auth.domain.User;
import com.apparel.erp.auth.mapper.UserMapper;
import com.apparel.erp.catalog.domain.Supplier;
import com.apparel.erp.catalog.dto.AddSkusToSpuRequest;
import com.apparel.erp.catalog.dto.CreateShopeeSkuMappingRequest;
import com.apparel.erp.catalog.dto.CreateSkuItemRequest;
import com.apparel.erp.catalog.dto.CreateSupplierRequest;
import com.apparel.erp.catalog.dto.CreateSupplierSkuMappingRequest;
import com.apparel.erp.catalog.dto.PatchShopeeSkuMappingRequest;
import com.apparel.erp.catalog.dto.PatchSupplierSkuMappingRequest;
import com.apparel.erp.catalog.dto.ShopeeSkuMappingResponse;
import com.apparel.erp.catalog.dto.SkuLookupItem;
import com.apparel.erp.catalog.dto.SkuResponse;
import com.apparel.erp.catalog.dto.SpuBatchMatrixRequest;
import com.apparel.erp.catalog.dto.SpuResponse;
import com.apparel.erp.catalog.dto.SupplierResponse;
import com.apparel.erp.catalog.dto.SupplierSkuMappingResponse;
import com.apparel.erp.catalog.dto.UpdateSpuRequest;
import com.apparel.erp.catalog.dto.UpdateStatusRequest;
import com.apparel.erp.catalog.dto.UpdateSupplierRequest;
import com.apparel.erp.catalog.mapper.SupplierMapper;
import com.apparel.erp.catalog.service.MappingService;
import com.apparel.erp.catalog.service.SpuService;
import com.apparel.erp.catalog.service.SupplierService;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.sequence.DocumentNumberGenerator;
import com.apparel.erp.common.sequence.DocumentSequenceType;
import com.apparel.erp.inventory.domain.AdjustmentReasonType;
import com.apparel.erp.inventory.domain.SkuInventory;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentItemRequest;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentRequest;
import com.apparel.erp.inventory.dto.InventoryAdjustmentResponse;
import com.apparel.erp.inventory.dto.InventoryLedgerItem;
import com.apparel.erp.inventory.dto.InventoryOverviewItem;
import com.apparel.erp.inventory.mapper.SkuInventoryMapper;
import com.apparel.erp.inventory.service.InventoryAdjustmentService;
import com.apparel.erp.inventory.service.InventoryQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class Phase2SqlServerIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private DocumentNumberGenerator documentNumberGenerator;

    @Autowired
    private SpuService spuService;

    @Autowired
    private SupplierService supplierService;

    @Autowired
    private SupplierMapper supplierMapper;

    @Autowired
    private MappingService mappingService;

    @Autowired
    private SkuInventoryMapper skuInventoryMapper;

    @Autowired
    private InventoryQueryService inventoryQueryService;

    @Autowired
    private InventoryAdjustmentService inventoryAdjustmentService;

    private Long operatorId;

    @BeforeEach
    void setUpOperator() {
        User admin = userMapper.findByUsername("testadmin")
                .orElseThrow(() -> new IllegalStateException("AdminInitializer should have created testadmin"));
        operatorId = admin.getId();
    }

    @Test
    @DisplayName("Flyway V1__init_schema.sql migration succeeds on real SQL Server")
    void flywayMigrationShouldSucceedOnSqlServer() {
        Integer appliedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.flyway_schema_history WHERE version = '1' AND success = 1",
                Integer.class);
        assertThat(appliedCount).isEqualTo(1);

        Integer tableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'dbo' AND TABLE_NAME IN "
                        + "('spus','skus','sku_inventories','suppliers','supplier_sku_mappings','shopee_sku_mappings',"
                        + "'inventory_ledger','inventory_adjustments','inventory_adjustment_items')",
                Integer.class);
        assertThat(tableCount).isEqualTo(9);
    }

    @Test
    @DisplayName("DocumentNumberGenerator formats all 6 sequence prefixes using Asia/Taipei date")
    void documentNumberGeneratorShouldUseTaipeiDateAndSequences() {
        // 2026-12-16T16:30:00Z is 2026-12-17 00:30:00+08:00 in Asia/Taipei
        Instant utcCrossMidnight = Instant.parse("2026-12-16T16:30:00Z");

        for (DocumentSequenceType type : DocumentSequenceType.values()) {
            String first = documentNumberGenerator.next(type, utcCrossMidnight);
            String second = documentNumberGenerator.next(type, utcCrossMidnight);

            Pattern pattern = Pattern.compile("^" + type.getPrefix() + "-20261217-\\d{6}$");
            assertThat(first).matches(pattern);
            assertThat(second).matches(pattern);
            long seq1 = Long.parseLong(first.substring(first.lastIndexOf('-') + 1));
            long seq2 = Long.parseLong(second.substring(second.lastIndexOf('-') + 1));
            assertThat(seq2).isGreaterThan(seq1);
        }
    }

    @Test
    @DisplayName("Catalog SPU/SKU batch matrix, mappings, lookup, and soft deactivation work end-to-end")
    void catalogAndMappingsLifecycleShouldWork() {
        SpuResponse spu = spuService.createSpuBatchMatrix(new SpuBatchMatrixRequest(
                "SPU-IT-001",
                "韓系顯瘦針織上衣",
                "上衣",
                "秋冬熱賣款",
                List.of(
                        new CreateSkuItemRequest("KNT-OAT-S", "燕麥色", "S", new BigDecimal("590.00")),
                        new CreateSkuItemRequest("KNT-BLK-M", "黑色", "M", new BigDecimal("590.00"))
                )
        ));

        assertThat(spu.id()).isNotNull();
        assertThat(spu.spuCode()).isEqualTo("SPU-IT-001");
        assertThat(spu.isActive()).isTrue();
        assertThat(spu.skus()).hasSize(2);

        // Verify sku_inventories initialized to 0 for each SKU
        for (SkuResponse sku : spu.skus()) {
            SkuInventory inv = skuInventoryMapper.findBySkuId(sku.id()).orElseThrow();
            assertThat(inv.getOnHand()).isZero();
            assertThat(inv.getReserved()).isZero();
            assertThat(inv.getAvgUnitCost()).isEqualByComparingTo("0.0000");
        }

        // Add new SKU to existing SPU
        List<SkuResponse> addedSkus = spuService.addSkusToSpu(spu.id(), new AddSkusToSpuRequest(
                List.of(new CreateSkuItemRequest("KNT-BLK-L", "黑色", "L", new BigDecimal("620.00")))
        ));
        assertThat(addedSkus).hasSize(1);
        Long skuId1 = spu.skus().get(0).id();
        Long skuId3 = addedSkus.get(0).id();
        assertThat(skuInventoryMapper.findBySkuId(skuId3)).isPresent();

        // Paginated SPU query
        PageResponse<SpuResponse> spuPage = spuService.listSpus("針織", true, 1, 20);
        assertThat(spuPage.totalElements()).isGreaterThanOrEqualTo(1);
        assertThat(spuPage.items().get(0).skus()).hasSize(3);

        // Supplier creation + FOR UPDATE lock test
        SupplierResponse supplier = supplierService.createSupplier(new CreateSupplierRequest(
                "SUP-IT-01", "東大門批發A廠商", "王小姐", "0912-345-678", "012-1234567890", "每週二結帳"
        ));
        Supplier lockedSupplier = supplierMapper.selectByIdForUpdate(supplier.id()).orElseThrow();
        assertThat(lockedSupplier.getSupplierCode()).isEqualTo("SUP-IT-01");

        // Supplier SKU mapping + uniqueness check
        SupplierSkuMappingResponse supMapping = mappingService.createSupplierSkuMapping(
                new CreateSupplierSkuMappingRequest(supplier.id(), skuId1, "FAC-8899-OAT-S", new BigDecimal("260.00"))
        );
        assertThat(supMapping.supplierSkuCode()).isEqualTo("FAC-8899-OAT-S");
        assertThat(supMapping.referencePurchasePrice()).isEqualByComparingTo("260.00");

        assertThatThrownBy(() -> mappingService.createSupplierSkuMapping(
                new CreateSupplierSkuMappingRequest(supplier.id(), skuId1, "FAC-8899-OAT-S", new BigDecimal("270.00"))
        ))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);

        // SKU lookup by supplier_sku_code with supplierId filter
        List<SkuLookupItem> lookupResults = spuService.lookupSkus("FAC-8899", supplier.id(), 10);
        assertThat(lookupResults).hasSize(1);
        assertThat(lookupResults.get(0).internalSkuCode()).isEqualTo("KNT-OAT-S");
        assertThat(lookupResults.get(0).supplierSkuCode()).isEqualTo("FAC-8899-OAT-S");
        assertThat(lookupResults.get(0).referencePurchasePrice()).isEqualByComparingTo("260.00");

        // Shopee SKU mapping (including Emoji in NVARCHAR) + uniqueness check + patch
        ShopeeSkuMappingResponse shopeeMapping = mappingService.createShopeeSkuMapping(
                new CreateShopeeSkuMappingRequest("24819201_9928172", "🔥韓系顯瘦針織上衣", "燕麥色 / S", skuId1)
        );
        assertThat(shopeeMapping.shopeeItemName()).isEqualTo("🔥韓系顯瘦針織上衣");

        assertThatThrownBy(() -> mappingService.createShopeeSkuMapping(
                new CreateShopeeSkuMappingRequest("24819201_9928172", "重複綁定", "S", skuId3)
        ))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);

        ShopeeSkuMappingResponse patchedShopee = mappingService.patchShopeeSkuMapping(
                shopeeMapping.id(), new PatchShopeeSkuMappingRequest(null, null, null, false));
        assertThat(patchedShopee.isActive()).isFalse();

        // Soft deactivation (no hard delete)
        SupplierSkuMappingResponse patchedSupMapping = mappingService.patchSupplierSkuMapping(
                supMapping.id(), new PatchSupplierSkuMappingRequest(new BigDecimal("265.00"), false));
        assertThat(patchedSupMapping.isActive()).isFalse();
        assertThat(patchedSupMapping.referencePurchasePrice()).isEqualByComparingTo("265.00");

        SkuResponse deactivatedSku = spuService.updateSkuStatus(skuId3, new UpdateStatusRequest(false));
        assertThat(deactivatedSku.isActive()).isFalse();

        SpuResponse updatedSpu = spuService.updateSpu(spu.id(), new UpdateSpuRequest(
                "韓系顯瘦針織上衣(停用)", "上衣", "已下架", false));
        assertThat(updatedSpu.isActive()).isFalse();

        SupplierResponse updatedSupplier = supplierService.updateSupplier(supplier.id(), new UpdateSupplierRequest(
                "東大門批發A廠商", "王小姐", "0912-345-678", "012-1234567890", "停用", false));
        assertThat(updatedSupplier.isActive()).isFalse();
    }

    @Test
    @DisplayName("Pessimistic ASC locking, UtcInstantTypeHandler, adjustments, shortage query, and ledger work on SQL Server")
    void inventoryLockingAdjustmentsUtcAndShortageShouldWork() {
        SpuResponse spu = spuService.createSpuBatchMatrix(new SpuBatchMatrixRequest(
                "SPU-INV-001",
                "法式百褶長裙",
                "下著",
                null,
                List.of(
                        new CreateSkuItemRequest("SKT-BLK-S", "黑色", "S", new BigDecimal("790.00")),
                        new CreateSkuItemRequest("SKT-BLK-M", "黑色", "M", new BigDecimal("790.00"))
                )
        ));
        Long skuA = spu.skus().get(0).id();
        Long skuB = spu.skus().get(1).id();

        // 1. Verify selectBySkuIdsOrderBySkuIdAscForUpdate locks and returns strictly ASC order
        List<SkuInventory> locked = skuInventoryMapper.selectBySkuIdsOrderBySkuIdAscForUpdate(List.of(skuB, skuA));
        assertThat(locked).extracting(SkuInventory::getSkuId).containsExactly(Math.min(skuA, skuB), Math.max(skuA, skuB));

        // 2. Duplicate skuId in same adjustment must fail
        assertThatThrownBy(() -> inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.SURPLUS,
                        null,
                        "重複SKU測試",
                        List.of(
                                new CreateInventoryAdjustmentItemRequest(skuA, 5, new BigDecimal("100.0000"), null),
                                new CreateInventoryAdjustmentItemRequest(skuA, 3, new BigDecimal("100.0000"), null)
                        )
                ), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("DUPLICATE_SKU_IN_ADJUSTMENT");

        // 3. SURPLUS when on_hand == 0 without unitCost must fail
        assertThatThrownBy(() -> inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.SURPLUS,
                        null,
                        "期初未填成本",
                        List.of(new CreateInventoryAdjustmentItemRequest(skuA, 10, null, null))
                ), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("SURPLUS_UNIT_COST_REQUIRED");

        // 4. SURPLUS opening balance with explicit UTC Instant -> verify UtcInstantTypeHandler zero drift
        Instant exactUtc = Instant.parse("2026-12-16T01:23:45.678Z");
        InventoryAdjustmentResponse openingAdj = inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.SURPLUS,
                        OffsetDateTime.ofInstant(exactUtc, ZoneOffset.UTC),
                        "期初開帳",
                        List.of(new CreateInventoryAdjustmentItemRequest(skuA, 10, new BigDecimal("100.5000"), "期初"))
                ), operatorId);

        assertThat(openingAdj.status()).isEqualTo("POSTED");
        assertThat(openingAdj.adjustmentNo()).startsWith("ADJ-");
        assertThat(openingAdj.adjustedAt()).isEqualTo(exactUtc);

        String rawSqlUtc = jdbcTemplate.queryForObject(
                "SELECT CONVERT(NVARCHAR(30), adjusted_at, 126) FROM dbo.inventory_adjustments WHERE id = ?",
                String.class, openingAdj.id());
        assertThat(rawSqlUtc).isEqualTo("2026-12-16T01:23:45.678");

        SkuInventory afterOpening = skuInventoryMapper.findBySkuId(skuA).orElseThrow();
        assertThat(afterOpening.getOnHand()).isEqualTo(10);
        assertThat(afterOpening.getAvgUnitCost()).isEqualByComparingTo("100.5000");

        // 5. SURPLUS when on_hand > 0 without unitCost -> defaults to current avg_unit_cost
        inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.SURPLUS,
                        null,
                        "盤盈沿用均價",
                        List.of(new CreateInventoryAdjustmentItemRequest(skuA, 5, null, null))
                ), operatorId);

        SkuInventory afterDefaultSurplus = skuInventoryMapper.findBySkuId(skuA).orElseThrow();
        assertThat(afterDefaultSurplus.getOnHand()).isEqualTo(15);
        assertThat(afterDefaultSurplus.getAvgUnitCost()).isEqualByComparingTo("100.5000");

        // 6. SURPLUS when on_hand > 0 with new unitCost -> weighted average
        // (15 * 100.5000 + 5 * 130.0000) / 20 = 2157.5 / 20 = 107.8750
        inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.SURPLUS,
                        null,
                        "盤盈新成本",
                        List.of(new CreateInventoryAdjustmentItemRequest(skuA, 5, new BigDecimal("130.0000"), null))
                ), operatorId);

        SkuInventory afterWeightedSurplus = skuInventoryMapper.findBySkuId(skuA).orElseThrow();
        assertThat(afterWeightedSurplus.getOnHand()).isEqualTo(20);
        assertThat(afterWeightedSurplus.getAvgUnitCost()).isEqualByComparingTo("107.8750");

        // 7. DEFICIT -> reduces on_hand, preserves avg_unit_cost
        inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.DEFICIT,
                        null,
                        "盤虧扣減",
                        List.of(new CreateInventoryAdjustmentItemRequest(skuA, 5, null, null))
                ), operatorId);

        SkuInventory afterDeficit = skuInventoryMapper.findBySkuId(skuA).orElseThrow();
        assertThat(afterDeficit.getOnHand()).isEqualTo(15);
        assertThat(afterDeficit.getAvgUnitCost()).isEqualByComparingTo("107.8750");

        // 8. SCRAP exceeding on_hand -> rejected with INSUFFICIENT_STOCK
        assertThatThrownBy(() -> inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.SCRAP,
                        null,
                        "報廢穿底測試",
                        List.of(new CreateInventoryAdjustmentItemRequest(skuA, 16, null, null))
                ), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("INSUFFICIENT_STOCK");

        // 9. Valid SCRAP -> reduces on_hand, preserves avg_unit_cost
        inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.SCRAP,
                        null,
                        "瑕疵報廢",
                        List.of(new CreateInventoryAdjustmentItemRequest(skuA, 5, null, null))
                ), operatorId);

        SkuInventory afterScrap = skuInventoryMapper.findBySkuId(skuA).orElseThrow();
        assertThat(afterScrap.getOnHand()).isEqualTo(10);
        assertThat(afterScrap.getAvgUnitCost()).isEqualByComparingTo("107.8750");

        // 10. Verify Append-Only ledger entries (5 adjustments for skuA)
        PageResponse<InventoryLedgerItem> ledgerPage = inventoryQueryService.listSkuLedger(skuA, 1, 20);
        assertThat(ledgerPage.totalElements()).isEqualTo(5);
        assertThat(ledgerPage.items().get(0).changeType()).isEqualTo("ADJUSTMENT_SCRAP");
        assertThat(ledgerPage.items().get(0).onHandDelta()).isEqualTo(-5);
        assertThat(ledgerPage.items().get(0).onHandAfter()).isEqualTo(10);
        assertThat(ledgerPage.items().get(0).createdBy()).isEqualTo(operatorId);
        assertThat(ledgerPage.items().get(0).createdByName()).isEqualTo("系統管理員");

        // 11. Verify shortage query (available = on_hand - reserved < 0)
        SkuInventory invB = skuInventoryMapper.findBySkuId(skuB).orElseThrow();
        invB.setReserved(4); // on_hand = 0, reserved = 4 -> available = -4
        skuInventoryMapper.updateInventory(invB);

        PageResponse<InventoryOverviewItem> shortages = inventoryQueryService.listInventories("SKT-BLK", true, true, 1, 20);
        assertThat(shortages.items()).hasSize(1);
        assertThat(shortages.items().get(0).skuId()).isEqualTo(skuB);
        assertThat(shortages.items().get(0).available()).isEqualTo(-4);

        // 12. Verify adjustment list query with Taiwan date range
        PageResponse<InventoryAdjustmentResponse> adjPage = inventoryAdjustmentService.listAdjustments(
                AdjustmentReasonType.SURPLUS, "期初", LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 16), 1, 20);
        assertThat(adjPage.items()).hasSize(1);
        assertThat(adjPage.items().get(0).id()).isEqualTo(openingAdj.id());
        assertThat(adjPage.items().get(0).items()).hasSize(1);
    }
}
