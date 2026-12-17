package com.apparel.erp;

import com.apparel.erp.auth.domain.User;
import com.apparel.erp.auth.mapper.UserMapper;
import com.apparel.erp.catalog.dto.CreateSkuItemRequest;
import com.apparel.erp.catalog.dto.CreateSupplierRequest;
import com.apparel.erp.catalog.dto.SpuBatchMatrixRequest;
import com.apparel.erp.catalog.dto.SpuResponse;
import com.apparel.erp.catalog.dto.SupplierResponse;
import com.apparel.erp.catalog.service.SpuService;
import com.apparel.erp.catalog.service.SupplierService;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.finance.domain.CostVarianceReferenceType;
import com.apparel.erp.finance.domain.CostVarianceType;
import com.apparel.erp.finance.dto.CostVarianceResponse;
import com.apparel.erp.finance.service.CostVarianceService;
import com.apparel.erp.inventory.domain.AdjustmentReasonType;
import com.apparel.erp.inventory.domain.SkuInventory;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentItemRequest;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentRequest;
import com.apparel.erp.inventory.dto.InventoryLedgerItem;
import com.apparel.erp.inventory.mapper.SkuInventoryMapper;
import com.apparel.erp.inventory.service.InventoryAdjustmentService;
import com.apparel.erp.inventory.service.InventoryQueryService;
import com.apparel.erp.purchasing.domain.ManualCreditEntryType;
import com.apparel.erp.purchasing.domain.PurchaseOrderStatus;
import com.apparel.erp.purchasing.dto.CreatePurchaseOrderItemRequest;
import com.apparel.erp.purchasing.dto.CreatePurchaseOrderRequest;
import com.apparel.erp.purchasing.dto.CreatePurchaseReturnItemRequest;
import com.apparel.erp.purchasing.dto.CreatePurchaseReturnRequest;
import com.apparel.erp.purchasing.dto.ManualSupplierCreditRequest;
import com.apparel.erp.purchasing.dto.PurchaseOrderCreditOffsetRequest;
import com.apparel.erp.purchasing.dto.PurchaseOrderDetailResponse;
import com.apparel.erp.purchasing.dto.PurchaseOrderSummaryResponse;
import com.apparel.erp.purchasing.dto.PurchaseReturnResponse;
import com.apparel.erp.purchasing.dto.ReversePurchaseOrderCreditOffsetRequest;
import com.apparel.erp.purchasing.dto.SupplierCreditLedgerItemResponse;
import com.apparel.erp.purchasing.dto.SupplierCreditLedgerPageResponse;
import com.apparel.erp.purchasing.dto.VoidPurchaseOrderRequest;
import com.apparel.erp.purchasing.service.PurchaseOrderService;
import com.apparel.erp.purchasing.service.PurchaseReturnService;
import com.apparel.erp.purchasing.service.SupplierCreditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class Phase2AuditEdgeCaseIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private SpuService spuService;

    @Autowired
    private SupplierService supplierService;

    @Autowired
    private SkuInventoryMapper skuInventoryMapper;

    @Autowired
    private InventoryQueryService inventoryQueryService;

    @Autowired
    private InventoryAdjustmentService inventoryAdjustmentService;

    @Autowired
    private PurchaseOrderService purchaseOrderService;

    @Autowired
    private SupplierCreditService supplierCreditService;

    @Autowired
    private PurchaseReturnService purchaseReturnService;

    @Autowired
    private CostVarianceService costVarianceService;

    private Long operatorId;

    @BeforeEach
    void setUpOperator() {
        User admin = userMapper.findByUsername("testadmin")
                .orElseThrow(() -> new IllegalStateException("AdminInitializer should have created testadmin"));
        operatorId = admin.getId();
    }

    private SupplierResponse createSupplier(String code, String name) {
        return supplierService.createSupplier(new CreateSupplierRequest(
                code, name, "稽核聯絡人", "0900-111-222", "012-000111222", "QA稽核廠商"
        ));
    }

    private SpuResponse createSpu(String spuCode, String skuCode1, String skuCode2) {
        return spuService.createSpuBatchMatrix(new SpuBatchMatrixRequest(
                spuCode,
                "QA稽核款-" + spuCode,
                "上衣",
                "邊界測試用",
                List.of(
                        new CreateSkuItemRequest(skuCode1, "黑色", "M", new BigDecimal("790.00")),
                        new CreateSkuItemRequest(skuCode2, "杏色", "L", new BigDecimal("790.00"))
                )
        ));
    }

    @Test
    @DisplayName("QA Edge Case 1: Partial credit offset blocks PO void until fully reversed; after void, avg_unit_cost stays unchanged and PURCHASE_VOID_VARIANCE is accurately recorded")
    void partialCreditOffsetMustBlockVoidUntilFullyReversedThenPreserveAvgCostAndRecordVariance() {
        SupplierResponse supplier = createSupplier("SUP-QA-VOID-01", "作廢折抵稽核廠商");
        SpuResponse spu = createSpu("SPU-QA-VOID-01", "QA-VOID-BLK-M", "QA-VOID-APR-L");
        Long skuId = spu.skus().get(0).id();

        // PO1: 10 @ 200.0000 = 2000.00
        PurchaseOrderDetailResponse po1 = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(supplier.id(), null, "稽核進貨單1",
                        List.of(new CreatePurchaseOrderItemRequest(skuId, "F-QA-1", 10, new BigDecimal("200.0000")))),
                operatorId);

        // PO2: 10 @ 260.0000 = 2600.00 -> on_hand = 20, avg_unit_cost = 230.0000
        purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(supplier.id(), null, "稽核進貨單2",
                        List.of(new CreatePurchaseOrderItemRequest(skuId, "F-QA-1", 10, new BigDecimal("260.0000")))),
                operatorId);

        SkuInventory invBefore = skuInventoryMapper.findBySkuId(skuId).orElseThrow();
        assertThat(invBefore.getOnHand()).isEqualTo(20);
        assertThat(invBefore.getAvgUnitCost()).isEqualByComparingTo("230.0000");

        // Fund supplier credit with 1000.00 and apply PARTIAL offset 400.00 on PO1 (total 2000.00)
        supplierCreditService.recordManualEntry(
                supplier.id(),
                new ManualSupplierCreditRequest(ManualCreditEntryType.OPENING_BALANCE, new BigDecimal("1000.00"), "期初儲值金"),
                operatorId);
        supplierCreditService.offsetPurchaseOrder(
                po1.id(),
                new PurchaseOrderCreditOffsetRequest(new BigDecimal("400.00"), "部分儲值金折抵"),
                operatorId);

        PurchaseOrderDetailResponse po1AfterPartialOffset = purchaseOrderService.getPurchaseOrderDetail(po1.id());
        assertThat(po1AfterPartialOffset.netCreditOffsetAmount()).isEqualByComparingTo("400.00");
        assertThat(po1AfterPartialOffset.remainingPayableAmount()).isEqualByComparingTo("1600.00");
        assertThat(po1AfterPartialOffset.paymentStatus()).isEqualTo("PARTIAL");

        // 1. Attempt void without reversing credit offset -> strictly blocked (409 PURCHASE_VOID_HAS_ACTIVE_FINANCIALS)
        assertThatThrownBy(() -> purchaseOrderService.voidPurchaseOrder(
                po1.id(), new VoidPurchaseOrderRequest("未沖正即嘗試作廢"), operatorId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(be.getCode()).isEqualTo("PURCHASE_VOID_HAS_ACTIVE_FINANCIALS");
                    @SuppressWarnings("unchecked")
                    Map<String, Object> details = (Map<String, Object>) be.getDetails();
                    assertThat((BigDecimal) details.get("netCreditOffsetAmount")).isEqualByComparingTo("400.00");
                });

        // Verify PO1 & inventory & cost_variances are completely untouched
        assertThat(purchaseOrderService.getPurchaseOrderDetail(po1.id()).status()).isEqualTo("POSTED");
        assertThat(skuInventoryMapper.findBySkuId(skuId).orElseThrow().getOnHand()).isEqualTo(20);
        assertThat(costVarianceService.listCostVariances(
                CostVarianceType.PURCHASE_VOID_VARIANCE, CostVarianceReferenceType.PURCHASE_ORDER, po1.id(),
                null, null, 1, 20).totalElements()).isZero();

        // 2. Partial reversal of 150.00 (remaining net offset = 250.00) -> void MUST STILL be blocked
        SupplierCreditLedgerItemResponse partialRev = supplierCreditService.reversePurchaseOrderOffset(
                po1.id(), new ReversePurchaseOrderCreditOffsetRequest(new BigDecimal("150.00"), "部分沖正"), operatorId);
        assertThat(partialRev.balanceAfter()).isEqualByComparingTo("750.00");

        assertThatThrownBy(() -> purchaseOrderService.voidPurchaseOrder(
                po1.id(), new VoidPurchaseOrderRequest("僅部分沖正即嘗試作廢"), operatorId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getCode()).isEqualTo("PURCHASE_VOID_HAS_ACTIVE_FINANCIALS");
                    @SuppressWarnings("unchecked")
                    Map<String, Object> details = (Map<String, Object>) be.getDetails();
                    assertThat((BigDecimal) details.get("netCreditOffsetAmount")).isEqualByComparingTo("250.00");
                });
        assertThat(purchaseOrderService.getPurchaseOrderDetail(po1.id()).status()).isEqualTo("POSTED");

        // 3. Reverse remaining 250.00 -> net offset becomes 0.00, credit balance restored to 1000.00
        SupplierCreditLedgerItemResponse finalRev = supplierCreditService.reversePurchaseOrderOffset(
                po1.id(), null, operatorId);
        assertThat(finalRev.amount()).isEqualByComparingTo("250.00");
        assertThat(finalRev.balanceAfter()).isEqualByComparingTo("1000.00");

        // 4. Void PO1 now succeeds:
        //    on_hand: 20 -> 10
        //    avg_unit_cost: strictly preserved at 230.0000
        //    PURCHASE_VOID_VARIANCE = 2000.00 - (10 * 230.0000) = -300.00
        PurchaseOrderDetailResponse voidedPo1 = purchaseOrderService.voidPurchaseOrder(
                po1.id(), new VoidPurchaseOrderRequest("完成沖正後正式作廢"), operatorId);
        assertThat(voidedPo1.status()).isEqualTo("VOIDED");
        assertThat(voidedPo1.voidVarianceAmount()).isEqualByComparingTo("-300.00");
        assertThat(voidedPo1.netCreditOffsetAmount()).isEqualByComparingTo("0.00");

        SkuInventory invAfterVoid1 = skuInventoryMapper.findBySkuId(skuId).orElseThrow();
        assertThat(invAfterVoid1.getOnHand()).isEqualTo(10);
        assertThat(invAfterVoid1.getAvgUnitCost()).isEqualByComparingTo("230.0000");

        PageResponse<InventoryLedgerItem> ledger1 = inventoryQueryService.listSkuLedger(skuId, 1, 5);
        assertThat(ledger1.items().get(0).changeType()).isEqualTo("PURCHASE_VOID_OUT");
        assertThat(ledger1.items().get(0).onHandBefore()).isEqualTo(20);
        assertThat(ledger1.items().get(0).onHandDelta()).isEqualTo(-10);
        assertThat(ledger1.items().get(0).onHandAfter()).isEqualTo(10);
        assertThat(ledger1.items().get(0).avgUnitCostBefore()).isEqualByComparingTo("230.0000");
        assertThat(ledger1.items().get(0).transactionUnitCost()).isEqualByComparingTo("230.0000");
        assertThat(ledger1.items().get(0).avgUnitCostAfter()).isEqualByComparingTo("230.0000");

        PageResponse<CostVarianceResponse> var1 = costVarianceService.listCostVariances(
                CostVarianceType.PURCHASE_VOID_VARIANCE, CostVarianceReferenceType.PURCHASE_ORDER, po1.id(),
                null, null, 1, 20);
        assertThat(var1.totalElements()).isEqualTo(1);
        assertThat(var1.items().get(0).varianceAmount()).isEqualByComparingTo("-300.00");

        // 5. Also verify POSITIVE PURCHASE_VOID_VARIANCE:
        //    PO3: 10 @ 310.0000 = 3100.00 -> on_hand = 20, avg_unit_cost = (10*230 + 10*310)/20 = 270.0000
        //    Void PO3 -> on_hand = 10, avg_unit_cost stays 270.0000, variance = 3100.00 - 2700.00 = +400.00
        PurchaseOrderDetailResponse po3 = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(supplier.id(), null, "高價進貨單3",
                        List.of(new CreatePurchaseOrderItemRequest(skuId, "F-QA-1", 10, new BigDecimal("310.0000")))),
                operatorId);
        assertThat(skuInventoryMapper.findBySkuId(skuId).orElseThrow().getAvgUnitCost())
                .isEqualByComparingTo("270.0000");

        PurchaseOrderDetailResponse voidedPo3 = purchaseOrderService.voidPurchaseOrder(
                po3.id(), new VoidPurchaseOrderRequest("高價進貨單作廢"), operatorId);
        assertThat(voidedPo3.voidVarianceAmount()).isEqualByComparingTo("400.00");
        SkuInventory invAfterVoid3 = skuInventoryMapper.findBySkuId(skuId).orElseThrow();
        assertThat(invAfterVoid3.getOnHand()).isEqualTo(10);
        assertThat(invAfterVoid3.getAvgUnitCost()).isEqualByComparingTo("270.0000");

        // Verify Append-Only supplier_credit_ledger integrity (4 rows: OPENING, OFFSET, partial REVERSAL, final REVERSAL)
        SupplierCreditLedgerPageResponse creditPage = supplierCreditService.listSupplierCreditLedger(
                supplier.id(), null, 1, 20);
        assertThat(creditPage.currentBalance()).isEqualByComparingTo("1000.00");
        assertThat(creditPage.ledger().totalElements()).isEqualTo(4);
    }

    @Test
    @DisplayName("QA Edge Case 2: After purchase return depletes on_hand to 0 (with avg_unit_cost > 0), subsequent PURCHASE_IN and SURPLUS trigger on_hand == 0 zero-reset")
    void purchaseReturnDepletingStockToZeroPreservesAvgCostAndTriggersZeroResetOnNextInbound() {
        SupplierResponse supplier = createSupplier("SUP-QA-RESET-01", "歸零重置稽核廠商");
        SpuResponse spu = createSpu("SPU-QA-RESET-01", "QA-RST-PO-M", "QA-RST-SUR-L");
        Long skuForPoReset = spu.skus().get(0).id();
        Long skuForSurplusReset = spu.skus().get(1).id();

        // Initial stock via PO:
        // skuForPoReset: 10 @ 215.5000 -> on_hand = 10, avg_unit_cost = 215.5000
        // skuForSurplusReset: 6 @ 340.2500 -> on_hand = 6, avg_unit_cost = 340.2500
        purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(supplier.id(), null, "初始進貨",
                        List.of(
                                new CreatePurchaseOrderItemRequest(skuForPoReset, null, 10, new BigDecimal("215.5000")),
                                new CreatePurchaseOrderItemRequest(skuForSurplusReset, null, 6, new BigDecimal("340.2500"))
                        )),
                operatorId);

        // Return ALL stock of both SKUs to supplier -> on_hand drops to 0 while avg_unit_cost remains > 0
        PurchaseReturnResponse pr = purchaseReturnService.createAndPostPurchaseReturn(
                new CreatePurchaseReturnRequest(
                        supplier.id(),
                        null,
                        "全數退回廠商",
                        List.of(
                                new CreatePurchaseReturnItemRequest(skuForPoReset, 10, new BigDecimal("2000.00")),
                                new CreatePurchaseReturnItemRequest(skuForSurplusReset, 6, new BigDecimal("2041.50"))
                        )
                ), operatorId);
        // Deducted = 2155.00 + 2041.50 = 4196.50, refund = 4041.50, variance = -155.00
        assertThat(pr.deductedInventoryCost()).isEqualByComparingTo("4196.50");
        assertThat(pr.varianceAmount()).isEqualByComparingTo("-155.00");

        SkuInventory invPoZero = skuInventoryMapper.findBySkuId(skuForPoReset).orElseThrow();
        assertThat(invPoZero.getOnHand()).isZero();
        assertThat(invPoZero.getAvgUnitCost()).isEqualByComparingTo("215.5000");

        SkuInventory invSurplusZero = skuInventoryMapper.findBySkuId(skuForSurplusReset).orElseThrow();
        assertThat(invSurplusZero.getOnHand()).isZero();
        assertThat(invSurplusZero.getAvgUnitCost()).isEqualByComparingTo("340.2500");

        // Branch A: Subsequent PURCHASE_IN on skuForPoReset (on_hand == 0, stale avg_unit_cost == 215.5000)
        // Must reset avg_unit_cost directly to 162.7500 (NOT blended with 215.5000)
        purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(supplier.id(), null, "歸零後重新進貨",
                        List.of(new CreatePurchaseOrderItemRequest(skuForPoReset, null, 4, new BigDecimal("162.7500")))),
                operatorId);

        SkuInventory invPoAfterReset = skuInventoryMapper.findBySkuId(skuForPoReset).orElseThrow();
        assertThat(invPoAfterReset.getOnHand()).isEqualTo(4);
        assertThat(invPoAfterReset.getAvgUnitCost()).isEqualByComparingTo("162.7500");

        PageResponse<InventoryLedgerItem> poResetLedger = inventoryQueryService.listSkuLedger(skuForPoReset, 1, 5);
        assertThat(poResetLedger.items().get(0).changeType()).isEqualTo("PURCHASE_IN");
        assertThat(poResetLedger.items().get(0).onHandBefore()).isZero();
        assertThat(poResetLedger.items().get(0).onHandDelta()).isEqualTo(4);
        assertThat(poResetLedger.items().get(0).onHandAfter()).isEqualTo(4);
        assertThat(poResetLedger.items().get(0).avgUnitCostBefore()).isEqualByComparingTo("215.5000");
        assertThat(poResetLedger.items().get(0).transactionUnitCost()).isEqualByComparingTo("162.7500");
        assertThat(poResetLedger.items().get(0).avgUnitCostAfter()).isEqualByComparingTo("162.7500");

        // Branch B: Subsequent ADJUSTMENT_SURPLUS on skuForSurplusReset (on_hand == 0, stale avg_unit_cost == 340.2500)
        // B.1: Omitting unitCost MUST be rejected even though stale avg_unit_cost > 0 (SPEC 3.2.2)
        assertThatThrownBy(() -> inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.SURPLUS,
                        null,
                        "歸零後盤盈未填成本",
                        List.of(new CreateInventoryAdjustmentItemRequest(skuForSurplusReset, 5, null, null))
                ), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("SURPLUS_UNIT_COST_REQUIRED");

        // B.2: Providing explicit unitCost = 188.1234 MUST reset avg_unit_cost directly to 188.1234
        inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.SURPLUS,
                        null,
                        "歸零後盤盈重設成本",
                        List.of(new CreateInventoryAdjustmentItemRequest(
                                skuForSurplusReset, 5, new BigDecimal("188.1234"), "重設單價"))
                ), operatorId);

        SkuInventory invSurplusAfterReset = skuInventoryMapper.findBySkuId(skuForSurplusReset).orElseThrow();
        assertThat(invSurplusAfterReset.getOnHand()).isEqualTo(5);
        assertThat(invSurplusAfterReset.getAvgUnitCost()).isEqualByComparingTo("188.1234");

        PageResponse<InventoryLedgerItem> surplusResetLedger = inventoryQueryService.listSkuLedger(skuForSurplusReset, 1, 5);
        assertThat(surplusResetLedger.items().get(0).changeType()).isEqualTo("ADJUSTMENT_SURPLUS");
        assertThat(surplusResetLedger.items().get(0).onHandBefore()).isZero();
        assertThat(surplusResetLedger.items().get(0).onHandDelta()).isEqualTo(5);
        assertThat(surplusResetLedger.items().get(0).onHandAfter()).isEqualTo(5);
        assertThat(surplusResetLedger.items().get(0).avgUnitCostBefore()).isEqualByComparingTo("340.2500");
        assertThat(surplusResetLedger.items().get(0).transactionUnitCost()).isEqualByComparingTo("188.1234");
        assertThat(surplusResetLedger.items().get(0).avgUnitCostAfter()).isEqualByComparingTo("188.1234");
    }

    @Test
    @DisplayName("QA Edge Case 3: Insufficient credit or withdrawal causing balance < 0 is rejected with zero residual rows in supplier_credit_ledger")
    void insufficientSupplierCreditOrNegativeBalanceWithdrawalLeavesZeroResidualLedgerRows() {
        SupplierResponse supplier = createSupplier("SUP-QA-CRD-01", "儲值金防負數稽核廠商");
        SpuResponse spu = createSpu("SPU-QA-CRD-01", "QA-CRD-BLK-M", "QA-CRD-APR-L");
        Long skuId = spu.skus().get(0).id();

        PurchaseOrderDetailResponse po = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(supplier.id(), null, "儲值金折抵測試PO",
                        List.of(new CreatePurchaseOrderItemRequest(skuId, null, 10, new BigDecimal("100.0000")))),
                operatorId);

        // 0. Fresh supplier has 0 rows in supplier_credit_ledger
        assertThat(countSupplierCreditRows(supplier.id())).isZero();

        // 1. Withdrawal from 0.00 balance -> rejected, 0 residual rows
        assertThatThrownBy(() -> supplierCreditService.recordManualEntry(
                supplier.id(),
                new ManualSupplierCreditRequest(ManualCreditEntryType.WITHDRAWAL_WRITEOFF, new BigDecimal("0.01"), "零餘額提領"),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
                    assertThat(be.getCode()).isEqualTo("INSUFFICIENT_SUPPLIER_CREDIT");
                });
        assertThat(countSupplierCreditRows(supplier.id())).isZero();

        // 2. PO offset from 0.00 balance -> rejected, 0 residual rows
        assertThatThrownBy(() -> supplierCreditService.offsetPurchaseOrder(
                po.id(),
                new PurchaseOrderCreditOffsetRequest(new BigDecimal("50.00"), "零餘額折抵"),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("INSUFFICIENT_SUPPLIER_CREDIT");
        assertThat(countSupplierCreditRows(supplier.id())).isZero();

        // 3. Seed OPENING_BALANCE = 250.00 -> exactly 1 row
        supplierCreditService.recordManualEntry(
                supplier.id(),
                new ManualSupplierCreditRequest(ManualCreditEntryType.OPENING_BALANCE, new BigDecimal("250.00"), "期初"),
                operatorId);
        assertThat(countSupplierCreditRows(supplier.id())).isEqualTo(1);

        // 4. Withdrawal 250.01 (would yield -0.01) -> rejected, still strictly 1 row and balance 250.00
        assertThatThrownBy(() -> supplierCreditService.recordManualEntry(
                supplier.id(),
                new ManualSupplierCreditRequest(ManualCreditEntryType.WITHDRAWAL_WRITEOFF, new BigDecimal("250.01"), "超額提領"),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("INSUFFICIENT_SUPPLIER_CREDIT");
        assertThat(countSupplierCreditRows(supplier.id())).isEqualTo(1);
        assertThat(supplierCreditService.listSupplierCreditLedger(supplier.id(), null, 1, 20).currentBalance())
                .isEqualByComparingTo("250.00");

        // 5. PO offset 250.01 (PO total is 1000.00, but balance is only 250.00) -> rejected, still strictly 1 row
        assertThatThrownBy(() -> supplierCreditService.offsetPurchaseOrder(
                po.id(),
                new PurchaseOrderCreditOffsetRequest(new BigDecimal("250.01"), "超餘額折抵"),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("INSUFFICIENT_SUPPLIER_CREDIT");
        assertThat(countSupplierCreditRows(supplier.id())).isEqualTo(1);
        assertThat(supplierCreditService.listSupplierCreditLedger(supplier.id(), null, 1, 20).currentBalance())
                .isEqualByComparingTo("250.00");

        // 6. Exact boundary withdrawal 250.00 -> balance == 0.00 succeeds (2 rows)
        SupplierCreditLedgerItemResponse exactZero = supplierCreditService.recordManualEntry(
                supplier.id(),
                new ManualSupplierCreditRequest(ManualCreditEntryType.WITHDRAWAL_WRITEOFF, new BigDecimal("250.00"), "全額提領結清"),
                operatorId);
        assertThat(exactZero.amount()).isEqualByComparingTo("-250.00");
        assertThat(exactZero.balanceAfter()).isEqualByComparingTo("0.00");
        assertThat(countSupplierCreditRows(supplier.id())).isEqualTo(2);

        // 7. Subsequent withdrawal 0.01 -> rejected, still strictly 2 rows
        assertThatThrownBy(() -> supplierCreditService.recordManualEntry(
                supplier.id(),
                new ManualSupplierCreditRequest(ManualCreditEntryType.WITHDRAWAL_WRITEOFF, new BigDecimal("0.01"), "歸零後再提領"),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("INSUFFICIENT_SUPPLIER_CREDIT");
        assertThat(countSupplierCreditRows(supplier.id())).isEqualTo(2);

        // 8. Defense-in-depth: DB CHECK constraint CK_scl_balance_non_neg rejects negative balance_after directly
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO dbo.supplier_credit_ledger "
                        + "(supplier_id, entry_type, reference_type, reference_id, amount, balance_after, note, created_by) "
                        + "VALUES (?, N'WITHDRAWAL_WRITEOFF', N'MANUAL', NULL, -1.00, -1.00, N'db_check', ?)",
                supplier.id(), operatorId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(countSupplierCreditRows(supplier.id())).isEqualTo(2);
    }

    @Test
    @DisplayName("QA Edge Case 4: Multi-SKU PO void is atomic on partial shortage, Taiwan date [startUtc, endUtc) boundary is exact, and DB FK prevents hard delete")
    void multiSkuVoidAtomicityTaiwanMidnightBoundaryAndNoDeleteFkShouldHold() {
        SupplierResponse supplier = createSupplier("SUP-QA-BND-01", "邊界與外鍵稽核廠商");
        SpuResponse spu = createSpu("SPU-QA-BND-01", "QA-BND-BLK-M", "QA-BND-APR-L");
        Long sku1 = spu.skus().get(0).id();
        Long sku2 = spu.skus().get(1).id();

        // 1. Multi-SKU PO created with descending skuId order (sku2 then sku1)
        //    Timestamp: 2026-12-16T15:59:59.999Z == 2026-12-16 23:59:59.999+08:00 (Taiwan 2026-12-16)
        Instant taipeiDec16End = Instant.parse("2026-12-16T15:59:59.999Z");
        PurchaseOrderDetailResponse poDec16 = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(
                        supplier.id(),
                        OffsetDateTime.ofInstant(taipeiDec16End, ZoneOffset.UTC),
                        "台灣12/16最後一毫秒",
                        List.of(
                                new CreatePurchaseOrderItemRequest(sku2, null, 5, new BigDecimal("150.0000")),
                                new CreatePurchaseOrderItemRequest(sku1, null, 10, new BigDecimal("100.0000"))
                        )
                ), operatorId);

        //    Timestamp: 2026-12-16T16:00:00.000Z == 2026-12-17 00:00:00.000+08:00 (Taiwan 2026-12-17)
        Instant taipeiDec17Start = Instant.parse("2026-12-16T16:00:00.000Z");
        PurchaseOrderDetailResponse poDec17 = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(
                        supplier.id(),
                        OffsetDateTime.ofInstant(taipeiDec17Start, ZoneOffset.UTC),
                        "台灣12/17第一毫秒",
                        List.of(new CreatePurchaseOrderItemRequest(sku1, null, 2, new BigDecimal("100.0000")))
                ), operatorId);

        // Verify exact half-open [startUtc, endUtc) Taiwan date filtering
        PageResponse<PurchaseOrderSummaryResponse> dec16Page = purchaseOrderService.listPurchaseOrders(
                supplier.id(), PurchaseOrderStatus.POSTED, null,
                LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 16), 1, 20);
        assertThat(dec16Page.items()).extracting(PurchaseOrderSummaryResponse::id).containsExactly(poDec16.id());

        PageResponse<PurchaseOrderSummaryResponse> dec17Page = purchaseOrderService.listPurchaseOrders(
                supplier.id(), PurchaseOrderStatus.POSTED, null,
                LocalDate.of(2026, 12, 17), LocalDate.of(2026, 12, 17), 1, 20);
        assertThat(dec17Page.items()).extracting(PurchaseOrderSummaryResponse::id).containsExactly(poDec17.id());

        // 2. Multi-SKU PO void atomicity: sku1 has 12 >= 10, but reduce sku2 from 5 to 4 (< 5)
        inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.DEFICIT,
                        null,
                        "扣減sku2使作廢不足",
                        List.of(new CreateInventoryAdjustmentItemRequest(sku2, 1, null, null))
                ), operatorId);

        assertThatThrownBy(() -> purchaseOrderService.voidPurchaseOrder(
                poDec16.id(), new VoidPurchaseOrderRequest("多SKU部分缺貨作廢"), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("PURCHASE_VOID_INSUFFICIENT_STOCK");

        // Verify NEITHER sku1 (still 12) NOR sku2 (still 4) was mutated and poDec16 remains POSTED
        assertThat(skuInventoryMapper.findBySkuId(sku1).orElseThrow().getOnHand()).isEqualTo(12);
        assertThat(skuInventoryMapper.findBySkuId(sku2).orElseThrow().getOnHand()).isEqualTo(4);
        assertThat(purchaseOrderService.getPurchaseOrderDetail(poDec16.id()).status()).isEqualTo("POSTED");

        // 3. Defense-in-depth: DB ON DELETE NO ACTION blocks hard deletion of referenced supplier & SKU
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM dbo.suppliers WHERE id = ?", supplier.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM dbo.skus WHERE id = ?", sku1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private int countSupplierCreditRows(Long supplierId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.supplier_credit_ledger WHERE supplier_id = ?",
                Integer.class, supplierId);
        return count != null ? count : 0;
    }
}
