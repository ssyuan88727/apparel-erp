package com.apparel.erp;

import com.apparel.erp.auth.domain.User;
import com.apparel.erp.auth.mapper.UserMapper;
import com.apparel.erp.catalog.dto.CreateSkuItemRequest;
import com.apparel.erp.catalog.dto.CreateSupplierRequest;
import com.apparel.erp.catalog.dto.SpuBatchMatrixRequest;
import com.apparel.erp.catalog.dto.SpuResponse;
import com.apparel.erp.catalog.dto.SupplierResponse;
import com.apparel.erp.catalog.dto.UpdateSupplierRequest;
import com.apparel.erp.catalog.service.SpuService;
import com.apparel.erp.catalog.service.SupplierService;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.security.JwtTokenProvider;
import com.apparel.erp.finance.domain.CostVarianceReferenceType;
import com.apparel.erp.finance.domain.CostVarianceType;
import com.apparel.erp.finance.domain.OperatingExpenseType;
import com.apparel.erp.finance.dto.CostVarianceResponse;
import com.apparel.erp.finance.dto.CreateOperatingExpenseRequest;
import com.apparel.erp.finance.dto.OperatingExpenseResponse;
import com.apparel.erp.finance.service.CostVarianceService;
import com.apparel.erp.finance.service.OperatingExpenseService;
import com.apparel.erp.inventory.domain.AdjustmentReasonType;
import com.apparel.erp.inventory.domain.SkuInventory;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentItemRequest;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentRequest;
import com.apparel.erp.inventory.dto.InventoryLedgerItem;
import com.apparel.erp.inventory.mapper.SkuInventoryMapper;
import com.apparel.erp.inventory.service.InventoryAdjustmentService;
import com.apparel.erp.inventory.service.InventoryQueryService;
import com.apparel.erp.purchasing.domain.ManualCreditEntryType;
import com.apparel.erp.purchasing.domain.PaymentMethod;
import com.apparel.erp.purchasing.domain.PurchaseOrderStatus;
import com.apparel.erp.purchasing.domain.SupplierCreditEntryType;
import com.apparel.erp.purchasing.dto.CreatePurchaseOrderItemRequest;
import com.apparel.erp.purchasing.dto.CreatePurchaseOrderRequest;
import com.apparel.erp.purchasing.dto.CreatePurchasePaymentRequest;
import com.apparel.erp.purchasing.dto.CreatePurchaseReturnItemRequest;
import com.apparel.erp.purchasing.dto.CreatePurchaseReturnRequest;
import com.apparel.erp.purchasing.dto.ManualSupplierCreditRequest;
import com.apparel.erp.purchasing.dto.PurchaseOrderCreditOffsetRequest;
import com.apparel.erp.purchasing.dto.PurchaseOrderDetailResponse;
import com.apparel.erp.purchasing.dto.PurchaseOrderSummaryResponse;
import com.apparel.erp.purchasing.dto.PurchasePaymentResponse;
import com.apparel.erp.purchasing.dto.PurchaseReturnResponse;
import com.apparel.erp.purchasing.dto.ReconcilePurchasePaymentRequest;
import com.apparel.erp.purchasing.dto.ReversePurchaseOrderCreditOffsetRequest;
import com.apparel.erp.purchasing.dto.SupplierCreditLedgerItemResponse;
import com.apparel.erp.purchasing.dto.SupplierCreditLedgerPageResponse;
import com.apparel.erp.purchasing.dto.VoidPurchaseOrderRequest;
import com.apparel.erp.purchasing.service.PurchaseOrderService;
import com.apparel.erp.purchasing.service.PurchasePaymentService;
import com.apparel.erp.purchasing.service.PurchaseReturnService;
import com.apparel.erp.purchasing.service.SupplierCreditService;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class Phase2PurchasingFinanceIntegrationTest {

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
    private SupplierCreditService supplierCreditService;

    @Autowired
    private PurchaseReturnService purchaseReturnService;

    @Autowired
    private OperatingExpenseService operatingExpenseService;

    @Autowired
    private CostVarianceService costVarianceService;

    private Long operatorId;

    @BeforeEach
    void setUpOperator() {
        User admin = userMapper.findByUsername("testadmin")
                .orElseThrow(() -> new IllegalStateException("AdminInitializer should have created testadmin"));
        operatorId = admin.getId();
    }

    private SupplierResponse createTestSupplier(String code, String name) {
        return supplierService.createSupplier(new CreateSupplierRequest(
                code, name, "聯絡人", "0911-222-333", "012-99887766", "測試廠商"
        ));
    }

    private SpuResponse createTestSpu(String spuCode, String skuCode1, String skuCode2) {
        return spuService.createSpuBatchMatrix(new SpuBatchMatrixRequest(
                spuCode,
                "測試服飾款-" + spuCode,
                "上衣",
                "整合測試用",
                List.of(
                        new CreateSkuItemRequest(skuCode1, "黑色", "M", new BigDecimal("690.00")),
                        new CreateSkuItemRequest(skuCode2, "白色", "L", new BigDecimal("690.00"))
                )
        ));
    }

    @Test
    @DisplayName("Purchase order posting recalculates moving weighted average, enforces active supplier and unique SKUs, and supports paginated query")
    void purchaseOrderPostingAndWeightedAverageShouldWork() {
        SupplierResponse supplier = createTestSupplier("SUP-PO-01", "進貨測試廠商");
        SpuResponse spu = createTestSpu("SPU-PO-01", "PO-BLK-M", "PO-WHT-L");
        Long sku1 = spu.skus().get(0).id();
        Long sku2 = spu.skus().get(1).id();

        // 1. Reject duplicate SKU in same PO
        assertThatThrownBy(() -> purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(
                        supplier.id(),
                        null,
                        "重複SKU",
                        List.of(
                                new CreatePurchaseOrderItemRequest(sku1, "FAC-1", 5, new BigDecimal("200.0000")),
                                new CreatePurchaseOrderItemRequest(sku1, "FAC-1", 3, new BigDecimal("200.0000"))
                        )
                ), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("DUPLICATE_SKU_IN_PURCHASE_ORDER");

        // 2. Reject inactive supplier
        SupplierResponse inactiveSup = createTestSupplier("SUP-PO-INACT", "停用廠商");
        supplierService.updateSupplier(inactiveSup.id(), new UpdateSupplierRequest(
                "停用廠商", null, null, null, "停用", false));
        assertThatThrownBy(() -> purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(
                        inactiveSup.id(),
                        null,
                        "停用廠商進貨",
                        List.of(new CreatePurchaseOrderItemRequest(sku1, null, 5, new BigDecimal("200.0000")))
                ), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("SUPPLIER_INACTIVE");

        // 3. Post PO #1 (on_hand == 0 -> reset avg_unit_cost)
        Instant po1Utc = Instant.parse("2026-12-16T02:00:00.000Z"); // 2026-12-16 10:00+08:00
        PurchaseOrderDetailResponse po1 = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(
                        supplier.id(),
                        OffsetDateTime.ofInstant(po1Utc, ZoneOffset.UTC),
                        "首批進貨",
                        List.of(
                                new CreatePurchaseOrderItemRequest(sku1, "F-BLK-M", 10, new BigDecimal("200.0000")),
                                new CreatePurchaseOrderItemRequest(sku2, "F-WHT-L", 5, new BigDecimal("180.5000"))
                        )
                ), operatorId);

        assertThat(po1.poNo()).startsWith("PO-");
        assertThat(po1.status()).isEqualTo("POSTED");
        assertThat(po1.totalAmount()).isEqualByComparingTo("2902.50"); // 2000.00 + 902.50
        assertThat(po1.remainingPayableAmount()).isEqualByComparingTo("2902.50");
        assertThat(po1.paymentStatus()).isEqualTo("UNPAID");
        assertThat(po1.purchasedAt()).isEqualTo(po1Utc);
        assertThat(po1.items()).hasSize(2);

        SkuInventory inv1AfterPo1 = skuInventoryMapper.findBySkuId(sku1).orElseThrow();
        assertThat(inv1AfterPo1.getOnHand()).isEqualTo(10);
        assertThat(inv1AfterPo1.getAvgUnitCost()).isEqualByComparingTo("200.0000");

        // 4. Post PO #2 for sku1 -> moving weighted average: (10*200 + 20*230) / 30 = 6600 / 30 = 220.0000
        PurchaseOrderDetailResponse po2 = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(
                        supplier.id(),
                        OffsetDateTime.ofInstant(po1Utc.plusSeconds(3600), ZoneOffset.UTC),
                        "追加進貨",
                        List.of(new CreatePurchaseOrderItemRequest(sku1, "F-BLK-M", 20, new BigDecimal("230.0000")))
                ), operatorId);

        assertThat(po2.totalAmount()).isEqualByComparingTo("4600.00");
        SkuInventory inv1AfterPo2 = skuInventoryMapper.findBySkuId(sku1).orElseThrow();
        assertThat(inv1AfterPo2.getOnHand()).isEqualTo(30);
        assertThat(inv1AfterPo2.getAvgUnitCost()).isEqualByComparingTo("220.0000");

        // Verify inventory_ledger PURCHASE_IN entries
        PageResponse<InventoryLedgerItem> ledgerPage = inventoryQueryService.listSkuLedger(sku1, 1, 20);
        assertThat(ledgerPage.totalElements()).isEqualTo(2);
        assertThat(ledgerPage.items().get(0).changeType()).isEqualTo("PURCHASE_IN");
        assertThat(ledgerPage.items().get(0).onHandBefore()).isEqualTo(10);
        assertThat(ledgerPage.items().get(0).onHandDelta()).isEqualTo(20);
        assertThat(ledgerPage.items().get(0).onHandAfter()).isEqualTo(30);
        assertThat(ledgerPage.items().get(0).avgUnitCostAfter()).isEqualByComparingTo("220.0000");

        // Verify paginated PO list with Taiwan date range
        PageResponse<PurchaseOrderSummaryResponse> poPage = purchaseOrderService.listPurchaseOrders(
                supplier.id(), PurchaseOrderStatus.POSTED, "進貨",
                LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 16), 1, 20);
        assertThat(poPage.totalElements()).isEqualTo(2);
    }

    @Test
    @DisplayName("Purchase payments enforce state transitions, CASH vs BANK_TRANSFER behavior, and overpayment guardrail")
    void purchasePaymentsLifecycleAndOverpaymentGuardShouldWork() {
        SupplierResponse supplier = createTestSupplier("SUP-PAY-01", "付款測試廠商");
        SpuResponse spu = createTestSpu("SPU-PAY-01", "PAY-BLK-M", "PAY-WHT-L");
        Long sku1 = spu.skus().get(0).id();

        PurchaseOrderDetailResponse po = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(
                        supplier.id(),
                        null,
                        "付款測試進貨單",
                        List.of(new CreatePurchaseOrderItemRequest(sku1, null, 10, new BigDecimal("100.0000")))
                ), operatorId);
        // Total = 1000.00

        // 1. CASH payment -> immediately RECONCILED
        PurchasePaymentResponse cashPay = purchasePaymentService.createPayment(
                po.id(),
                new CreatePurchasePaymentRequest(PaymentMethod.CASH, new BigDecimal("400.00"), null, "現金訂金"),
                operatorId);
        assertThat(cashPay.paymentNo()).startsWith("PAY-");
        assertThat(cashPay.status()).isEqualTo("RECONCILED");
        assertThat(cashPay.reconciledAt()).isNotNull();

        // 2. BANK_TRANSFER payment -> PENDING_CONFIRMATION
        PurchasePaymentResponse bankPay = purchasePaymentService.createPayment(
                po.id(),
                new CreatePurchasePaymentRequest(PaymentMethod.BANK_TRANSFER, new BigDecimal("600.00"), null, "尾款匯款"),
                operatorId);
        assertThat(bankPay.status()).isEqualTo("PENDING_CONFIRMATION");
        assertThat(bankPay.reconciledAt()).isNull();

        PurchaseOrderDetailResponse poPending = purchaseOrderService.getPurchaseOrderDetail(po.id());
        assertThat(poPending.reconciledPaidAmount()).isEqualByComparingTo("400.00");
        assertThat(poPending.pendingPaidAmount()).isEqualByComparingTo("600.00");
        assertThat(poPending.remainingPayableAmount()).isEqualByComparingTo("0.00");
        assertThat(poPending.paymentStatus()).isEqualTo("PENDING_CONFIRMATION");

        // 3. Overpayment guardrail -> blocked
        assertThatThrownBy(() -> purchasePaymentService.createPayment(
                po.id(),
                new CreatePurchasePaymentRequest(PaymentMethod.CASH, new BigDecimal("0.01"), null, "超付測試"),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("PURCHASE_PAYMENT_EXCEEDS_PAYABLE");

        // 4. Reconcile BANK_TRANSFER -> RECONCILED
        Instant reconcileUtc = Instant.parse("2026-12-16T05:30:00.000Z");
        PurchasePaymentResponse reconciled = purchasePaymentService.reconcilePayment(
                bankPay.id(),
                new ReconcilePurchasePaymentRequest(OffsetDateTime.ofInstant(reconcileUtc, ZoneOffset.UTC)));
        assertThat(reconciled.status()).isEqualTo("RECONCILED");
        assertThat(reconciled.reconciledAt()).isEqualTo(reconcileUtc);

        PurchaseOrderDetailResponse poPaid = purchaseOrderService.getPurchaseOrderDetail(po.id());
        assertThat(poPaid.paymentStatus()).isEqualTo("PAID");

        // 5. Re-reconcile already RECONCILED payment -> 409 INVALID_PAYMENT_STATUS_TRANSITION
        assertThatThrownBy(() -> purchasePaymentService.reconcilePayment(bankPay.id(), null))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("INVALID_PAYMENT_STATUS_TRANSITION");

        // 6. Void RECONCILED payment -> VOIDED, freeing up 600.00 payable
        PurchasePaymentResponse voided = purchasePaymentService.voidPayment(bankPay.id());
        assertThat(voided.status()).isEqualTo("VOIDED");
        assertThat(voided.voidedAt()).isNotNull();

        PurchaseOrderDetailResponse poAfterVoidPay = purchaseOrderService.getPurchaseOrderDetail(po.id());
        assertThat(poAfterVoidPay.remainingPayableAmount()).isEqualByComparingTo("600.00");
        assertThat(poAfterVoidPay.paymentStatus()).isEqualTo("PARTIAL");

        // 7. Re-void already VOIDED payment -> 409 PAYMENT_ALREADY_VOIDED
        assertThatThrownBy(() -> purchasePaymentService.voidPayment(bankPay.id()))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("PAYMENT_ALREADY_VOIDED");
    }

    @Test
    @DisplayName("Immutable supplier credit ledger enforces balance >= 0, manual entries, PO offset, and VOID_REVERSAL")
    void supplierCreditLedgerManualOffsetReverseAndNonNegativeGuardShouldWork() {
        SupplierResponse supplier = createTestSupplier("SUP-CRD-01", "儲值金測試廠商");
        SpuResponse spu = createTestSpu("SPU-CRD-01", "CRD-BLK-M", "CRD-WHT-L");
        Long sku1 = spu.skus().get(0).id();

        PurchaseOrderDetailResponse po = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(
                        supplier.id(),
                        null,
                        "折抵測試進貨單",
                        List.of(new CreatePurchaseOrderItemRequest(sku1, null, 10, new BigDecimal("100.0000")))
                ), operatorId);
        // PO total = 1000.00

        // 1. Initial balance is 0.00; withdrawal must fail
        assertThatThrownBy(() -> supplierCreditService.recordManualEntry(
                supplier.id(),
                new ManualSupplierCreditRequest(ManualCreditEntryType.WITHDRAWAL_WRITEOFF, new BigDecimal("1.00"), "餘額不足"),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("INSUFFICIENT_SUPPLIER_CREDIT");

        // 2. OPENING_BALANCE +1500.00
        SupplierCreditLedgerItemResponse opening = supplierCreditService.recordManualEntry(
                supplier.id(),
                new ManualSupplierCreditRequest(ManualCreditEntryType.OPENING_BALANCE, new BigDecimal("1500.00"), "期初儲值金"),
                operatorId);
        assertThat(opening.entryType()).isEqualTo("OPENING_BALANCE");
        assertThat(opening.amount()).isEqualByComparingTo("1500.00");
        assertThat(opening.balanceAfter()).isEqualByComparingTo("1500.00");

        // 3. WITHDRAWAL_WRITEOFF -300.00 -> balance 1200.00
        SupplierCreditLedgerItemResponse withdrawal = supplierCreditService.recordManualEntry(
                supplier.id(),
                new ManualSupplierCreditRequest(ManualCreditEntryType.WITHDRAWAL_WRITEOFF, new BigDecimal("300.00"), "退還現金"),
                operatorId);
        assertThat(withdrawal.amount()).isEqualByComparingTo("-300.00");
        assertThat(withdrawal.balanceAfter()).isEqualByComparingTo("1200.00");

        // 4. Offset exceeding PO remaining payable (1100 > 1000) -> blocked
        assertThatThrownBy(() -> supplierCreditService.offsetPurchaseOrder(
                po.id(),
                new PurchaseOrderCreditOffsetRequest(new BigDecimal("1100.00"), "超額折抵"),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("CREDIT_OFFSET_EXCEEDS_PAYABLE");

        // 5. Valid PURCHASE_OFFSET -700.00 -> balance 500.00, PO remaining 300.00
        SupplierCreditLedgerItemResponse offset1 = supplierCreditService.offsetPurchaseOrder(
                po.id(),
                new PurchaseOrderCreditOffsetRequest(new BigDecimal("700.00"), "首次折抵"),
                operatorId);
        assertThat(offset1.entryType()).isEqualTo("PURCHASE_OFFSET");
        assertThat(offset1.amount()).isEqualByComparingTo("-700.00");
        assertThat(offset1.balanceAfter()).isEqualByComparingTo("500.00");

        // 6. Attempt another offset exceeding remaining supplier balance (600 > 500) -> blocked
        // First create a larger PO so PO payable doesn't trigger first
        PurchaseOrderDetailResponse po2 = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(
                        supplier.id(),
                        null,
                        "第二張進貨單",
                        List.of(new CreatePurchaseOrderItemRequest(sku1, null, 10, new BigDecimal("100.0000")))
                ), operatorId);
        assertThatThrownBy(() -> supplierCreditService.offsetPurchaseOrder(
                po2.id(),
                new PurchaseOrderCreditOffsetRequest(new BigDecimal("600.00"), "餘額不足折抵"),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("INSUFFICIENT_SUPPLIER_CREDIT");

        // 7. Reverse exceeding current offset (800 > 700) -> blocked
        assertThatThrownBy(() -> supplierCreditService.reversePurchaseOrderOffset(
                po.id(),
                new ReversePurchaseOrderCreditOffsetRequest(new BigDecimal("800.00"), "超額沖正"),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("REVERSE_AMOUNT_EXCEEDS_OFFSET");

        // 8. Partial reverse +200.00 -> balance 700.00, PO net offset 500.00
        SupplierCreditLedgerItemResponse rev1 = supplierCreditService.reversePurchaseOrderOffset(
                po.id(),
                new ReversePurchaseOrderCreditOffsetRequest(new BigDecimal("200.00"), "部分沖正"),
                operatorId);
        assertThat(rev1.entryType()).isEqualTo("VOID_REVERSAL");
        assertThat(rev1.amount()).isEqualByComparingTo("200.00");
        assertThat(rev1.balanceAfter()).isEqualByComparingTo("700.00");

        // 9. Full reverse (amount = null) -> reverses remaining 500.00 -> balance 1200.00
        SupplierCreditLedgerItemResponse rev2 = supplierCreditService.reversePurchaseOrderOffset(
                po.id(), null, operatorId);
        assertThat(rev2.amount()).isEqualByComparingTo("500.00");
        assertThat(rev2.balanceAfter()).isEqualByComparingTo("1200.00");

        // 10. Reverse again when net offset == 0 -> blocked
        assertThatThrownBy(() -> supplierCreditService.reversePurchaseOrderOffset(po.id(), null, operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("NO_CREDIT_OFFSET_TO_REVERSE");

        // 11. Verify paginated ledger query and Append-Only count (5 rows total)
        SupplierCreditLedgerPageResponse ledgerResp = supplierCreditService.listSupplierCreditLedger(
                supplier.id(), null, 1, 20);
        assertThat(ledgerResp.currentBalance()).isEqualByComparingTo("1200.00");
        assertThat(ledgerResp.ledger().totalElements()).isEqualTo(5);

        // Filtered query by entryType
        SupplierCreditLedgerPageResponse offsetOnly = supplierCreditService.listSupplierCreditLedger(
                supplier.id(), SupplierCreditEntryType.PURCHASE_OFFSET, 1, 20);
        assertThat(offsetOnly.ledger().totalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("Purchase return deducts stock at current avg_unit_cost, credits supplier ledger, and records PURCHASE_RETURN_VARIANCE")
    void purchaseReturnAndVarianceShouldWork() {
        SupplierResponse supplier = createTestSupplier("SUP-PR-01", "退貨測試廠商");
        SpuResponse spu = createTestSpu("SPU-PR-01", "PR-BLK-M", "PR-WHT-L");
        Long sku1 = spu.skus().get(0).id();

        // Build stock: 10 @ 200 + 20 @ 230 -> on_hand = 30, avg_unit_cost = 220.0000
        purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(supplier.id(), null, "進貨1",
                        List.of(new CreatePurchaseOrderItemRequest(sku1, null, 10, new BigDecimal("200.0000")))),
                operatorId);
        purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(supplier.id(), null, "進貨2",
                        List.of(new CreatePurchaseOrderItemRequest(sku1, null, 20, new BigDecimal("230.0000")))),
                operatorId);

        // 1. Reject duplicate SKU
        assertThatThrownBy(() -> purchaseReturnService.createAndPostPurchaseReturn(
                new CreatePurchaseReturnRequest(supplier.id(), null, "重複",
                        List.of(
                                new CreatePurchaseReturnItemRequest(sku1, 2, new BigDecimal("400.00")),
                                new CreatePurchaseReturnItemRequest(sku1, 1, new BigDecimal("200.00"))
                        )), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("DUPLICATE_SKU_IN_PURCHASE_RETURN");

        // 2. Reject return exceeding on_hand (31 > 30)
        assertThatThrownBy(() -> purchaseReturnService.createAndPostPurchaseReturn(
                new CreatePurchaseReturnRequest(supplier.id(), null, "超退",
                        List.of(new CreatePurchaseReturnItemRequest(sku1, 31, new BigDecimal("6000.00")))),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("PURCHASE_RETURN_INSUFFICIENT_STOCK");

        // 3. Valid return: 5 pcs, current avg_unit_cost = 220.0000 -> deducted cost = 1100.00, refund = 1000.00
        // Variance = 1000.00 - 1100.00 = -100.00
        Instant returnUtc = Instant.parse("2026-12-16T04:00:00.000Z");
        PurchaseReturnResponse pr = purchaseReturnService.createAndPostPurchaseReturn(
                new CreatePurchaseReturnRequest(
                        supplier.id(),
                        OffsetDateTime.ofInstant(returnUtc, ZoneOffset.UTC),
                        "瑕疵退回廠商",
                        List.of(new CreatePurchaseReturnItemRequest(sku1, 5, new BigDecimal("1000.00")))
                ), operatorId);

        assertThat(pr.returnNo()).startsWith("PR-");
        assertThat(pr.status()).isEqualTo("POSTED");
        assertThat(pr.creditRefundAmount()).isEqualByComparingTo("1000.00");
        assertThat(pr.deductedInventoryCost()).isEqualByComparingTo("1100.00");
        assertThat(pr.varianceAmount()).isEqualByComparingTo("-100.00");
        assertThat(pr.items()).hasSize(1);
        assertThat(pr.items().get(0).unitCostSnapshot()).isEqualByComparingTo("220.0000");

        // Stock reduced to 25, avg_unit_cost strictly preserved at 220.0000
        SkuInventory invAfterPr = skuInventoryMapper.findBySkuId(sku1).orElseThrow();
        assertThat(invAfterPr.getOnHand()).isEqualTo(25);
        assertThat(invAfterPr.getAvgUnitCost()).isEqualByComparingTo("220.0000");

        // Supplier credit ledger credited +1000.00
        SupplierCreditLedgerPageResponse creditPage = supplierCreditService.listSupplierCreditLedger(
                supplier.id(), null, 1, 20);
        assertThat(creditPage.currentBalance()).isEqualByComparingTo("1000.00");
        assertThat(creditPage.ledger().items().get(0).entryType()).isEqualTo("PURCHASE_RETURN");
        assertThat(creditPage.ledger().items().get(0).referenceNo()).isEqualTo(pr.returnNo());

        // Cost variance recorded as PURCHASE_RETURN_VARIANCE (-100.00)
        PageResponse<CostVarianceResponse> variancePage = costVarianceService.listCostVariances(
                CostVarianceType.PURCHASE_RETURN_VARIANCE,
                CostVarianceReferenceType.PURCHASE_RETURN,
                pr.id(),
                LocalDate.of(2026, 12, 16),
                LocalDate.of(2026, 12, 16),
                1, 20);
        assertThat(variancePage.totalElements()).isEqualTo(1);
        assertThat(variancePage.items().get(0).varianceAmount()).isEqualByComparingTo("-100.00");
        assertThat(variancePage.items().get(0).referenceNo()).isEqualTo(pr.returnNo());

        // 4. Zero-variance return (5 * 220.0000 = 1100.00, refund = 1100.00) -> no cost_variances row created
        PurchaseReturnResponse prZeroVar = purchaseReturnService.createAndPostPurchaseReturn(
                new CreatePurchaseReturnRequest(
                        supplier.id(),
                        OffsetDateTime.ofInstant(returnUtc.plusSeconds(60), ZoneOffset.UTC),
                        "等值退回",
                        List.of(new CreatePurchaseReturnItemRequest(sku1, 5, new BigDecimal("1100.00")))
                ), operatorId);
        assertThat(prZeroVar.varianceAmount()).isEqualByComparingTo("0.00");
        PageResponse<CostVarianceResponse> zeroVarQuery = costVarianceService.listCostVariances(
                null, CostVarianceReferenceType.PURCHASE_RETURN, prZeroVar.id(), null, null, 1, 20);
        assertThat(zeroVarQuery.totalElements()).isZero();

        // Paginated purchase return list
        PageResponse<PurchaseReturnResponse> prList = purchaseReturnService.listPurchaseReturns(
                supplier.id(), null, LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 16), 1, 20);
        assertThat(prList.totalElements()).isEqualTo(2);
    }

    @Test
    @DisplayName("Purchase order void enforces dual guardrails, preserves avg_unit_cost, and records PURCHASE_VOID_VARIANCE")
    void purchaseOrderVoidDualGuardrailsAndVarianceShouldWork() {
        SupplierResponse supplier = createTestSupplier("SUP-VOID-01", "作廢測試廠商");
        SpuResponse spu = createTestSpu("SPU-VOID-01", "VOID-BLK-M", "VOID-WHT-L");
        Long sku1 = spu.skus().get(0).id();

        // PO1: 10 @ 200.0000 = 2000.00
        PurchaseOrderDetailResponse po1 = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(supplier.id(), null, "PO1",
                        List.of(new CreatePurchaseOrderItemRequest(sku1, null, 10, new BigDecimal("200.0000")))),
                operatorId);
        // PO2: 10 @ 260.0000 = 2600.00 -> on_hand = 20, avg_unit_cost = 230.0000
        purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(supplier.id(), null, "PO2",
                        List.of(new CreatePurchaseOrderItemRequest(sku1, null, 10, new BigDecimal("260.0000")))),
                operatorId);

        // Give supplier credit and attach BOTH a pending payment AND a credit offset to PO1
        supplierCreditService.recordManualEntry(
                supplier.id(),
                new ManualSupplierCreditRequest(ManualCreditEntryType.OPENING_BALANCE, new BigDecimal("500.00"), "期初"),
                operatorId);
        PurchasePaymentResponse payment = purchasePaymentService.createPayment(
                po1.id(),
                new CreatePurchasePaymentRequest(PaymentMethod.BANK_TRANSFER, new BigDecimal("500.00"), null, "匯款"),
                operatorId);
        supplierCreditService.offsetPurchaseOrder(
                po1.id(),
                new PurchaseOrderCreditOffsetRequest(new BigDecimal("300.00"), "折抵"),
                operatorId);

        // 1. Guardrail 1: blocked while active payment AND net credit offset exist
        assertThatThrownBy(() -> purchaseOrderService.voidPurchaseOrder(
                po1.id(), new VoidPurchaseOrderRequest("誤開"), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("PURCHASE_VOID_HAS_ACTIVE_FINANCIALS");

        // Void payment -> still blocked because net credit offset = 300.00 != 0.00
        purchasePaymentService.voidPayment(payment.id());
        assertThatThrownBy(() -> purchaseOrderService.voidPurchaseOrder(
                po1.id(), new VoidPurchaseOrderRequest("誤開"), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("PURCHASE_VOID_HAS_ACTIVE_FINANCIALS");

        // Reverse credit offset -> Guardrail 1 cleared
        supplierCreditService.reversePurchaseOrderOffset(po1.id(), null, operatorId);

        // 2. Guardrail 2: reduce on_hand to 8 (< 10) via DEFICIT adjustment -> void must be blocked
        inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.DEFICIT,
                        null,
                        "模擬已消耗庫存",
                        List.of(new CreateInventoryAdjustmentItemRequest(sku1, 12, null, null))
                ), operatorId);
        assertThat(skuInventoryMapper.findBySkuId(sku1).orElseThrow().getOnHand()).isEqualTo(8);

        assertThatThrownBy(() -> purchaseOrderService.voidPurchaseOrder(
                po1.id(), new VoidPurchaseOrderRequest("庫存不足作廢"), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("PURCHASE_VOID_INSUFFICIENT_STOCK");

        // Restore on_hand back to 20 keeping avg_unit_cost = 230.0000
        inventoryAdjustmentService.createAndPostAdjustment(
                new CreateInventoryAdjustmentRequest(
                        AdjustmentReasonType.SURPLUS,
                        null,
                        "補回庫存",
                        List.of(new CreateInventoryAdjustmentItemRequest(sku1, 12, new BigDecimal("230.0000"), null))
                ), operatorId);

        // 3. Void PO1 succeeds:
        //    on_hand: 20 -> 10
        //    avg_unit_cost: strictly preserved at 230.0000
        //    variance = 2000.00 - (10 * 230.0000) = -300.00
        PurchaseOrderDetailResponse voidedPo = purchaseOrderService.voidPurchaseOrder(
                po1.id(), new VoidPurchaseOrderRequest("重複開單作廢"), operatorId);

        assertThat(voidedPo.status()).isEqualTo("VOIDED");
        assertThat(voidedPo.voidedAt()).isNotNull();
        assertThat(voidedPo.voidReason()).isEqualTo("重複開單作廢");
        assertThat(voidedPo.paymentStatus()).isEqualTo("VOIDED");
        assertThat(voidedPo.remainingPayableAmount()).isEqualByComparingTo("0.00");
        assertThat(voidedPo.voidVarianceAmount()).isEqualByComparingTo("-300.00");

        SkuInventory invAfterVoid = skuInventoryMapper.findBySkuId(sku1).orElseThrow();
        assertThat(invAfterVoid.getOnHand()).isEqualTo(10);
        assertThat(invAfterVoid.getAvgUnitCost()).isEqualByComparingTo("230.0000");

        // Verify inventory_ledger PURCHASE_VOID_OUT
        PageResponse<InventoryLedgerItem> ledgerPage = inventoryQueryService.listSkuLedger(sku1, 1, 5);
        assertThat(ledgerPage.items().get(0).changeType()).isEqualTo("PURCHASE_VOID_OUT");
        assertThat(ledgerPage.items().get(0).onHandDelta()).isEqualTo(-10);
        assertThat(ledgerPage.items().get(0).avgUnitCostBefore()).isEqualByComparingTo("230.0000");
        assertThat(ledgerPage.items().get(0).avgUnitCostAfter()).isEqualByComparingTo("230.0000");

        // Verify cost_variances PURCHASE_VOID_VARIANCE (-300.00)
        PageResponse<CostVarianceResponse> variancePage = costVarianceService.listCostVariances(
                CostVarianceType.PURCHASE_VOID_VARIANCE,
                CostVarianceReferenceType.PURCHASE_ORDER,
                po1.id(),
                null, null, 1, 20);
        assertThat(variancePage.totalElements()).isEqualTo(1);
        assertThat(variancePage.items().get(0).varianceAmount()).isEqualByComparingTo("-300.00");
        assertThat(variancePage.items().get(0).referenceNo()).isEqualTo(po1.poNo());

        // 4. Double-void blocked (409)
        assertThatThrownBy(() -> purchaseOrderService.voidPurchaseOrder(
                po1.id(), new VoidPurchaseOrderRequest("再次作廢"), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("PURCHASE_ORDER_ALREADY_VOIDED");

        // 5. Payment & credit offset on VOIDED PO blocked (409)
        assertThatThrownBy(() -> purchasePaymentService.createPayment(
                po1.id(),
                new CreatePurchasePaymentRequest(PaymentMethod.CASH, new BigDecimal("100.00"), null, null),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("PURCHASE_ORDER_NOT_POSTED");

        assertThatThrownBy(() -> supplierCreditService.offsetPurchaseOrder(
                po1.id(),
                new PurchaseOrderCreditOffsetRequest(new BigDecimal("100.00"), null),
                operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo("PURCHASE_ORDER_NOT_POSTED");
    }

    @Test
    @DisplayName("Operating expenses are recorded independently without touching SKU avg_unit_cost and support pagination")
    void operatingExpensesAndCostVariancesQueryShouldWork() {
        SupplierResponse supplier = createTestSupplier("SUP-EXP-01", "運費測試廠商");
        SpuResponse spu = createTestSpu("SPU-EXP-01", "EXP-BLK-M", "EXP-WHT-L");
        Long sku1 = spu.skus().get(0).id();

        PurchaseOrderDetailResponse po = purchaseOrderService.createAndPostPurchaseOrder(
                new CreatePurchaseOrderRequest(supplier.id(), null, "含運費進貨單",
                        List.of(new CreatePurchaseOrderItemRequest(sku1, null, 10, new BigDecimal("250.0000")))),
                operatorId);

        Instant incurredUtc = Instant.parse("2026-12-16T06:15:30.123Z");
        OperatingExpenseResponse shipping = operatingExpenseService.createExpense(
                new CreateOperatingExpenseRequest(
                        OperatingExpenseType.PURCHASE_SHIPPING,
                        po.id(),
                        new BigDecimal("350.00"),
                        OffsetDateTime.ofInstant(incurredUtc, ZoneOffset.UTC),
                        "韓國空運進貨運費"
                ), operatorId);

        assertThat(shipping.expenseNo()).startsWith("EXP-");
        assertThat(shipping.expenseType()).isEqualTo("PURCHASE_SHIPPING");
        assertThat(shipping.purchaseOrderId()).isEqualTo(po.id());
        assertThat(shipping.poNo()).isEqualTo(po.poNo());
        assertThat(shipping.amount()).isEqualByComparingTo("350.00");
        assertThat(shipping.incurredAt()).isEqualTo(incurredUtc);

        // Verify UTC zero drift on operating_expenses.incurred_at
        String rawSqlUtc = jdbcTemplate.queryForObject(
                "SELECT CONVERT(NVARCHAR(30), incurred_at, 126) FROM dbo.operating_expenses WHERE id = ?",
                String.class, shipping.id());
        assertThat(rawSqlUtc).isEqualTo("2026-12-16T06:15:30.123");

        // Strictly verify SKU avg_unit_cost is untouched (still 250.0000, NOT 285.0000)
        SkuInventory inv = skuInventoryMapper.findBySkuId(sku1).orElseThrow();
        assertThat(inv.getAvgUnitCost()).isEqualByComparingTo("250.0000");

        // Standalone packaging expense (no PO linked)
        OperatingExpenseResponse packaging = operatingExpenseService.createExpense(
                new CreateOperatingExpenseRequest(
                        OperatingExpenseType.PACKAGING,
                        null,
                        new BigDecimal("180.00"),
                        OffsetDateTime.ofInstant(incurredUtc.plusSeconds(120), ZoneOffset.UTC),
                        "破壞袋與出貨標籤"
                ), operatorId);
        assertThat(packaging.purchaseOrderId()).isNull();
        assertThat(packaging.poNo()).isNull();

        // Non-existent PO -> 404
        assertThatThrownBy(() -> operatingExpenseService.createExpense(
                new CreateOperatingExpenseRequest(
                        OperatingExpenseType.MISC,
                        -999999L,
                        new BigDecimal("50.00"),
                        null,
                        "不存在PO"
                ), operatorId))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.NOT_FOUND);

        // Paginated query with Taiwan date range and filter
        PageResponse<OperatingExpenseResponse> allExp = operatingExpenseService.listExpenses(
                null, null, null, LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 16), 1, 20);
        assertThat(allExp.totalElements()).isGreaterThanOrEqualTo(2);

        PageResponse<OperatingExpenseResponse> poExp = operatingExpenseService.listExpenses(
                OperatingExpenseType.PURCHASE_SHIPPING, po.id(), "空運",
                LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 16), 1, 20);
        assertThat(poExp.totalElements()).isEqualTo(1);
        assertThat(poExp.items().get(0).id()).isEqualTo(shipping.id());
    }

    @Test
    @DisplayName("Purchasing and finance REST endpoints route, validate, and serialize ApiResponse cleanly with JWT")
    void purchasingAndFinanceRestEndpointsShouldWorkWithJwt() throws Exception {
        String bearer = "Bearer " + jwtTokenProvider.generateToken(operatorId, "testadmin");
        SupplierResponse supplier = createTestSupplier("SUP-API-01", "API測試廠商");
        SpuResponse spu = createTestSpu("SPU-API-01", "API-BLK-M", "API-WHT-L");
        Long skuId = spu.skus().get(0).id();

        // POST /api/v1/purchase-orders
        String poBody = """
                {
                  "supplierId": %d,
                  "note": "HTTP整合測試進貨",
                  "items": [
                    { "skuId": %d, "supplierSkuCode": "FAC-API-1", "quantity": 5, "unitCost": 200.0000 }
                  ]
                }
                """.formatted(supplier.id(), skuId);

        mockMvc.perform(post("/api/v1/purchase-orders")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(poBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("POSTED"))
                .andExpect(jsonPath("$.data.totalAmount").value(1000.00));

        // GET /api/v1/purchase-orders
        mockMvc.perform(get("/api/v1/purchase-orders")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .param("supplierId", supplier.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // POST /api/v1/suppliers/{supplierId}/credit-ledger/manual & GET
        String manualCreditBody = """
                {
                  "entryType": "OPENING_BALANCE",
                  "amount": 500.00,
                  "note": "API期初儲值金"
                }
                """;
        mockMvc.perform(post("/api/v1/suppliers/{supplierId}/credit-ledger/manual", supplier.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(manualCreditBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.balanceAfter").value(500.00));

        mockMvc.perform(get("/api/v1/suppliers/{supplierId}/credit-ledger", supplier.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentBalance").value(500.00))
                .andExpect(jsonPath("$.data.ledger.totalElements").value(1));

        // POST & GET /api/v1/purchase-returns
        long returnVarianceCountBefore = costVarianceService.listCostVariances(
                CostVarianceType.PURCHASE_RETURN_VARIANCE, null, null, null, null, 1, 1).totalElements();
        String returnBody = """
                {
                  "supplierId": %d,
                  "note": "API退貨",
                  "items": [
                    { "skuId": %d, "quantity": 2, "refundAmount": 350.00 }
                  ]
                }
                """.formatted(supplier.id(), skuId);
        mockMvc.perform(post("/api/v1/purchase-returns")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(returnBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.varianceAmount").value(-50.00));

        mockMvc.perform(get("/api/v1/purchase-returns")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .param("supplierId", supplier.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // POST & GET /api/v1/operating-expenses
        String expenseBody = """
                {
                  "expenseType": "PURCHASE_SHIPPING",
                  "amount": 120.00,
                  "note": "API進貨運費"
                }
                """;
        mockMvc.perform(post("/api/v1/operating-expenses")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expenseBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.amount").value(120.00));

        mockMvc.perform(get("/api/v1/operating-expenses")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // GET /api/v1/cost-variances
        mockMvc.perform(get("/api/v1/cost-variances")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .param("varianceType", "PURCHASE_RETURN_VARIANCE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalElements").value(returnVarianceCountBefore + 1));
    }
}
