package com.apparel.erp.purchasing.service;

import com.apparel.erp.catalog.domain.Supplier;
import com.apparel.erp.catalog.mapper.SupplierMapper;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.sequence.DocumentNumberGenerator;
import com.apparel.erp.common.sequence.DocumentSequenceType;
import com.apparel.erp.finance.domain.CostVariance;
import com.apparel.erp.finance.domain.CostVarianceReferenceType;
import com.apparel.erp.finance.domain.CostVarianceType;
import com.apparel.erp.finance.mapper.CostVarianceMapper;
import com.apparel.erp.inventory.domain.InventoryChangeType;
import com.apparel.erp.inventory.domain.InventoryCostCalculator;
import com.apparel.erp.inventory.domain.InventoryLedger;
import com.apparel.erp.inventory.domain.InventoryReferenceType;
import com.apparel.erp.inventory.domain.SkuInventory;
import com.apparel.erp.inventory.mapper.InventoryLedgerMapper;
import com.apparel.erp.inventory.mapper.SkuInventoryMapper;
import com.apparel.erp.purchasing.domain.PurchaseOrder;
import com.apparel.erp.purchasing.domain.PurchaseOrderItem;
import com.apparel.erp.purchasing.domain.PurchaseOrderItemView;
import com.apparel.erp.purchasing.domain.PurchaseOrderStatus;
import com.apparel.erp.purchasing.domain.PurchaseOrderSummaryRow;
import com.apparel.erp.purchasing.domain.PurchasePaymentView;
import com.apparel.erp.purchasing.domain.SupplierCreditLedgerView;
import com.apparel.erp.purchasing.dto.CreatePurchaseOrderItemRequest;
import com.apparel.erp.purchasing.dto.CreatePurchaseOrderRequest;
import com.apparel.erp.purchasing.dto.PurchaseOrderDetailResponse;
import com.apparel.erp.purchasing.dto.PurchaseOrderItemResponse;
import com.apparel.erp.purchasing.dto.PurchaseOrderSummaryResponse;
import com.apparel.erp.purchasing.dto.PurchasePaymentResponse;
import com.apparel.erp.purchasing.dto.SupplierCreditLedgerItemResponse;
import com.apparel.erp.purchasing.dto.VoidPurchaseOrderRequest;
import com.apparel.erp.purchasing.mapper.PurchaseOrderMapper;
import com.apparel.erp.purchasing.mapper.PurchasePaymentMapper;
import com.apparel.erp.purchasing.mapper.SupplierCreditLedgerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PurchaseOrderService {

    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(
            InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

    private final PurchaseOrderMapper purchaseOrderMapper;
    private final PurchasePaymentMapper purchasePaymentMapper;
    private final SupplierCreditLedgerMapper supplierCreditLedgerMapper;
    private final SupplierMapper supplierMapper;
    private final SkuInventoryMapper skuInventoryMapper;
    private final InventoryLedgerMapper inventoryLedgerMapper;
    private final CostVarianceMapper costVarianceMapper;
    private final InventoryCostCalculator inventoryCostCalculator;
    private final DocumentNumberGenerator documentNumberGenerator;

    public PageResponse<PurchaseOrderSummaryResponse> listPurchaseOrders(
            Long supplierId,
            PurchaseOrderStatus status,
            String keyword,
            LocalDate startDate,
            LocalDate endDate,
            Integer page,
            Integer size) {
        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);
        String statusStr = status != null ? status.name() : null;
        String trimmedKeyword = trimToNull(keyword);

        Instant startUtc = startDate != null
                ? startDate.atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant()
                : null;
        Instant endUtc = endDate != null
                ? endDate.plusDays(1).atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant()
                : null;

        long total = purchaseOrderMapper.countByCondition(supplierId, statusStr, trimmedKeyword, startUtc, endUtc);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<PurchaseOrderSummaryResponse> items = purchaseOrderMapper.selectPageByCondition(
                        supplierId, statusStr, trimmedKeyword, startUtc, endUtc, offset, normalizedSize)
                .stream()
                .map(this::toSummaryResponse)
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    public PurchaseOrderDetailResponse getPurchaseOrderDetail(Long poId) {
        PurchaseOrderSummaryRow summary = purchaseOrderMapper.findSummaryById(poId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND",
                        "找不到指定的進貨單：" + poId));

        List<PurchaseOrderItemResponse> items = purchaseOrderMapper.selectItemsByPurchaseOrderId(poId)
                .stream()
                .map(this::toItemResponse)
                .toList();

        List<PurchasePaymentResponse> payments = purchasePaymentMapper.selectViewsByPurchaseOrderId(poId)
                .stream()
                .map(this::toPaymentResponse)
                .toList();

        List<SupplierCreditLedgerItemResponse> creditOffsets = supplierCreditLedgerMapper
                .selectViewsByPurchaseOrderId(poId)
                .stream()
                .map(this::toCreditLedgerItemResponse)
                .toList();

        BigDecimal voidVarianceAmount = null;
        if (PurchaseOrderStatus.VOIDED.name().equals(summary.getStatus())) {
            List<CostVariance> variances = costVarianceMapper.selectByReference(
                    CostVarianceReferenceType.PURCHASE_ORDER.name(), poId);
            voidVarianceAmount = variances.isEmpty() ? ZERO_MONEY : variances.get(0).getVarianceAmount();
        }

        BigDecimal activePaid = summary.getReconciledPaidAmount().add(summary.getPendingPaidAmount())
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        BigDecimal remaining = calculateRemainingPayable(
                summary.getStatus(), summary.getTotalAmount(), activePaid, summary.getNetCreditOffsetAmount());
        String paymentStatus = resolvePaymentStatus(
                summary.getStatus(), summary.getTotalAmount(), summary.getReconciledPaidAmount(),
                summary.getPendingPaidAmount(), summary.getNetCreditOffsetAmount());

        return new PurchaseOrderDetailResponse(
                summary.getId(),
                summary.getPoNo(),
                summary.getSupplierId(),
                summary.getSupplierCode(),
                summary.getSupplierName(),
                summary.getStatus(),
                summary.getTotalAmount(),
                summary.getReconciledPaidAmount(),
                summary.getPendingPaidAmount(),
                activePaid,
                summary.getNetCreditOffsetAmount(),
                remaining,
                paymentStatus,
                voidVarianceAmount,
                summary.getPurchasedAt(),
                summary.getNote(),
                summary.getVoidedAt(),
                summary.getVoidReason(),
                summary.getCreatedBy(),
                summary.getCreatedByName(),
                summary.getCreatedAt(),
                summary.getUpdatedAt(),
                items,
                payments,
                creditOffsets
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public PurchaseOrderDetailResponse createAndPostPurchaseOrder(
            CreatePurchaseOrderRequest request, Long operatorId) {
        // 1. Validate no duplicate skuId in the same PO
        Set<Long> seenSkuIds = new HashSet<>();
        for (CreatePurchaseOrderItemRequest item : request.items()) {
            if (!seenSkuIds.add(item.skuId())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "DUPLICATE_SKU_IN_PURCHASE_ORDER",
                        "同一張進貨單禁止重複出現相同 SKU ID：" + item.skuId());
            }
        }

        // 2. Validate supplier exists and is active
        Supplier supplier = supplierMapper.findById(request.supplierId())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SUPPLIER_NOT_FOUND",
                        "找不到指定的廠商：" + request.supplierId()));
        if (!Boolean.TRUE.equals(supplier.getIsActive())) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "SUPPLIER_INACTIVE",
                    "廠商已停用，無法建立進貨單：" + supplier.getSupplierCode());
        }

        // 3. Deduplicate and sort skuIds ASC, then lock sku_inventories with UPDLOCK, ROWLOCK
        List<Long> sortedSkuIds = seenSkuIds.stream().sorted().toList();
        List<SkuInventory> lockedInventories =
                skuInventoryMapper.selectBySkuIdsOrderBySkuIdAscForUpdate(sortedSkuIds);

        Map<Long, SkuInventory> inventoryMap = new LinkedHashMap<>();
        for (SkuInventory inv : lockedInventories) {
            inventoryMap.put(inv.getSkuId(), inv);
        }
        for (Long skuId : sortedSkuIds) {
            if (!inventoryMap.containsKey(skuId)) {
                throw new BusinessException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND",
                        "找不到指定的 SKU 庫存紀錄：" + skuId);
            }
        }

        // 4. Pre-compute scaled unitCost, lineAmount, and totalAmount
        BigDecimal totalAmount = ZERO_MONEY;
        List<PreparedPoItem> preparedItems = new ArrayList<>(request.items().size());
        for (CreatePurchaseOrderItemRequest itemReq : request.items()) {
            BigDecimal scaledUnitCost = itemReq.unitCost().setScale(
                    InventoryCostCalculator.COST_SCALE, InventoryCostCalculator.ROUNDING);
            BigDecimal lineAmount = inventoryCostCalculator.calculateTotalCost(itemReq.quantity(), scaledUnitCost);
            totalAmount = totalAmount.add(lineAmount);
            preparedItems.add(new PreparedPoItem(itemReq, scaledUnitCost, lineAmount));
        }
        totalAmount = totalAmount.setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

        // 5. Generate PO number and insert POSTED header
        String poNo = documentNumberGenerator.next(DocumentSequenceType.PO);
        Instant purchasedAt = request.purchasedAt() != null ? request.purchasedAt().toInstant() : Instant.now();

        PurchaseOrder po = new PurchaseOrder();
        po.setPoNo(poNo);
        po.setSupplierId(supplier.getId());
        po.setStatus(PurchaseOrderStatus.POSTED.name());
        po.setTotalAmount(totalAmount);
        po.setPurchasedAt(purchasedAt);
        po.setNote(trimToNull(request.note()));
        po.setCreatedBy(operatorId);
        purchaseOrderMapper.insertHeader(po);

        // 6. Insert items, recalculate moving weighted average cost, update inventory, append ledger
        for (PreparedPoItem prepared : preparedItems) {
            CreatePurchaseOrderItemRequest itemReq = prepared.request();
            SkuInventory inv = inventoryMap.get(itemReq.skuId());
            int oldOnHand = inv.getOnHand();
            int reserved = inv.getReserved();
            BigDecimal oldAvgCost = inv.getAvgUnitCost();
            int qty = itemReq.quantity();

            BigDecimal newAvgCost = inventoryCostCalculator.calculateWeightedAverageOnInbound(
                    oldOnHand, oldAvgCost, qty, prepared.unitCost());
            int newOnHand = oldOnHand + qty;

            PurchaseOrderItem poItem = new PurchaseOrderItem();
            poItem.setPurchaseOrderId(po.getId());
            poItem.setSkuId(itemReq.skuId());
            poItem.setSupplierSkuCode(trimToNull(itemReq.supplierSkuCode()));
            poItem.setQuantity(qty);
            poItem.setUnitCost(prepared.unitCost());
            poItem.setLineAmount(prepared.lineAmount());
            purchaseOrderMapper.insertItem(poItem);

            inv.setOnHand(newOnHand);
            inv.setAvgUnitCost(newAvgCost);
            skuInventoryMapper.updateInventory(inv);

            InventoryLedger ledger = new InventoryLedger();
            ledger.setSkuId(itemReq.skuId());
            ledger.setChangeType(InventoryChangeType.PURCHASE_IN.name());
            ledger.setReferenceType(InventoryReferenceType.PURCHASE_ORDER.name());
            ledger.setReferenceId(po.getId());
            ledger.setOnHandBefore(oldOnHand);
            ledger.setOnHandDelta(qty);
            ledger.setOnHandAfter(newOnHand);
            ledger.setReservedBefore(reserved);
            ledger.setReservedDelta(0);
            ledger.setReservedAfter(reserved);
            ledger.setAvgUnitCostBefore(oldAvgCost);
            ledger.setTransactionUnitCost(prepared.unitCost());
            ledger.setAvgUnitCostAfter(newAvgCost);
            ledger.setNote(trimToNull(request.note()) != null
                    ? trimToNull(request.note())
                    : "進貨單過帳入庫 (" + poNo + ")");
            ledger.setCreatedBy(operatorId);
            inventoryLedgerMapper.insert(ledger);
        }

        return getPurchaseOrderDetail(po.getId());
    }

    /**
     * Voids a POSTED purchase order under strict 3-layer deadlock-free pessimistic locking:
     * Layer 1: suppliers -> Layer 2: purchase_orders -> Layer 3: sku_inventories (sku_id ASC).
     */
    @Transactional(rollbackFor = Exception.class)
    public PurchaseOrderDetailResponse voidPurchaseOrder(
            Long poId, VoidPurchaseOrderRequest request, Long operatorId) {
        // 0. Unlocked read solely to discover supplierId for Layer 1 lock
        PurchaseOrder initialPo = purchaseOrderMapper.findById(poId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND",
                        "找不到指定的進貨單：" + poId));

        // Layer 1: lock suppliers
        supplierMapper.selectByIdForUpdate(initialPo.getSupplierId())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SUPPLIER_NOT_FOUND",
                        "找不到進貨單對應的廠商：" + initialPo.getSupplierId()));

        // Layer 2: lock purchase_orders
        PurchaseOrder lockedPo = purchaseOrderMapper.selectByIdForUpdate(poId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND",
                        "找不到指定的進貨單：" + poId));

        // Immediately verify status == POSTED after acquiring lock
        if (!PurchaseOrderStatus.POSTED.name().equals(lockedPo.getStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, "PURCHASE_ORDER_ALREADY_VOIDED",
                    "進貨單已作廢，無法重複作廢：" + lockedPo.getPoNo());
        }

        // Guardrail 1: No active payments (PENDING_CONFIRMATION / RECONCILED) and net credit offset == 0.00
        long activePaymentCount = purchasePaymentMapper.countActiveByPurchaseOrderId(poId);
        BigDecimal netCreditSum = supplierCreditLedgerMapper.sumPurchaseOrderOffsetNet(poId);
        if (activePaymentCount > 0 || netCreditSum.compareTo(BigDecimal.ZERO) != 0) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("activePaymentCount", activePaymentCount);
            details.put("netCreditOffsetAmount", netCreditSum.negate()
                    .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING));
            throw new BusinessException(HttpStatus.CONFLICT, "PURCHASE_VOID_HAS_ACTIVE_FINANCIALS",
                    "進貨單作廢失敗：尚存在有效付款紀錄或未沖正之儲值金折抵，請先作廢付款或沖正儲值金折抵。",
                    details);
        }

        // Load PO items and acquire Layer 3 lock on sku_inventories in strictly ascending sku_id order
        List<PurchaseOrderItemView> poItems = purchaseOrderMapper.selectItemsByPurchaseOrderId(poId);
        List<Long> sortedSkuIds = poItems.stream()
                .map(PurchaseOrderItemView::getSkuId)
                .distinct()
                .sorted()
                .toList();
        List<SkuInventory> lockedInventories =
                skuInventoryMapper.selectBySkuIdsOrderBySkuIdAscForUpdate(sortedSkuIds);

        Map<Long, SkuInventory> inventoryMap = new LinkedHashMap<>();
        for (SkuInventory inv : lockedInventories) {
            inventoryMap.put(inv.getSkuId(), inv);
        }

        // Guardrail 2: Verify on_hand >= purchased qty for every item (no negative stock)
        List<Map<String, Object>> shortages = new ArrayList<>();
        for (PurchaseOrderItemView item : poItems) {
            SkuInventory inv = inventoryMap.get(item.getSkuId());
            if (inv == null) {
                throw new BusinessException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND",
                        "找不到指定的 SKU 庫存紀錄：" + item.getSkuId());
            }
            if (inv.getOnHand() < item.getQuantity()) {
                Map<String, Object> detail = new LinkedHashMap<>();
                detail.put("skuId", item.getSkuId());
                detail.put("internalSkuCode", item.getInternalSkuCode());
                detail.put("requiredQty", item.getQuantity());
                detail.put("currentOnHand", inv.getOnHand());
                shortages.add(detail);
            }
        }
        if (!shortages.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "PURCHASE_VOID_INSUFFICIENT_STOCK",
                    "進貨單作廢失敗：部分 SKU 實際庫存不足，無法穿底扣減，請改走廠商退貨流程。",
                    shortages);
        }

        // Execute void: deduct on_hand, preserve avg_unit_cost, append PURCHASE_VOID_OUT ledger, record variance if != 0
        Instant voidedAt = Instant.now();
        String voidReason = request != null ? trimToNull(request.voidReason()) : null;
        BigDecimal totalDeductedInventoryCost = ZERO_MONEY;

        for (PurchaseOrderItemView item : poItems) {
            SkuInventory inv = inventoryMap.get(item.getSkuId());
            int oldOnHand = inv.getOnHand();
            int reserved = inv.getReserved();
            int qty = item.getQuantity();
            int newOnHand = oldOnHand - qty;
            // Strictly preserve current avg_unit_cost (SPEC 5.2)
            BigDecimal currentAvgCost = inv.getAvgUnitCost();

            BigDecimal itemDeductedCost = inventoryCostCalculator.calculateTotalCost(qty, currentAvgCost);
            totalDeductedInventoryCost = totalDeductedInventoryCost.add(itemDeductedCost);

            inv.setOnHand(newOnHand);
            skuInventoryMapper.updateInventory(inv);

            InventoryLedger ledger = new InventoryLedger();
            ledger.setSkuId(item.getSkuId());
            ledger.setChangeType(InventoryChangeType.PURCHASE_VOID_OUT.name());
            ledger.setReferenceType(InventoryReferenceType.PURCHASE_ORDER.name());
            ledger.setReferenceId(poId);
            ledger.setOnHandBefore(oldOnHand);
            ledger.setOnHandDelta(-qty);
            ledger.setOnHandAfter(newOnHand);
            ledger.setReservedBefore(reserved);
            ledger.setReservedDelta(0);
            ledger.setReservedAfter(reserved);
            ledger.setAvgUnitCostBefore(currentAvgCost);
            ledger.setTransactionUnitCost(currentAvgCost);
            ledger.setAvgUnitCostAfter(currentAvgCost);
            ledger.setNote(voidReason != null ? voidReason : "進貨單作廢出庫 (" + lockedPo.getPoNo() + ")");
            ledger.setCreatedBy(operatorId);
            inventoryLedgerMapper.insert(ledger);
        }

        BigDecimal voidVariance = inventoryCostCalculator.calculateVariance(
                lockedPo.getTotalAmount(), totalDeductedInventoryCost);
        if (voidVariance.compareTo(BigDecimal.ZERO) != 0) {
            CostVariance variance = new CostVariance();
            variance.setVarianceType(CostVarianceType.PURCHASE_VOID_VARIANCE.name());
            variance.setReferenceType(CostVarianceReferenceType.PURCHASE_ORDER.name());
            variance.setReferenceId(poId);
            variance.setVarianceAmount(voidVariance);
            variance.setOccurredAt(voidedAt);
            variance.setNote(voidReason != null ? voidReason : "進貨單作廢價差 (" + lockedPo.getPoNo() + ")");
            variance.setCreatedBy(operatorId);
            costVarianceMapper.insert(variance);
        }

        purchaseOrderMapper.markVoided(poId, voidedAt, voidReason);
        return getPurchaseOrderDetail(poId);
    }

    private PurchaseOrderSummaryResponse toSummaryResponse(PurchaseOrderSummaryRow row) {
        BigDecimal activePaid = row.getReconciledPaidAmount().add(row.getPendingPaidAmount())
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        BigDecimal remaining = calculateRemainingPayable(
                row.getStatus(), row.getTotalAmount(), activePaid, row.getNetCreditOffsetAmount());
        String paymentStatus = resolvePaymentStatus(
                row.getStatus(), row.getTotalAmount(), row.getReconciledPaidAmount(),
                row.getPendingPaidAmount(), row.getNetCreditOffsetAmount());

        return new PurchaseOrderSummaryResponse(
                row.getId(),
                row.getPoNo(),
                row.getSupplierId(),
                row.getSupplierCode(),
                row.getSupplierName(),
                row.getStatus(),
                row.getTotalAmount(),
                row.getReconciledPaidAmount(),
                row.getPendingPaidAmount(),
                activePaid,
                row.getNetCreditOffsetAmount(),
                remaining,
                paymentStatus,
                row.getPurchasedAt(),
                row.getNote(),
                row.getVoidedAt(),
                row.getVoidReason(),
                row.getCreatedBy(),
                row.getCreatedByName(),
                row.getCreatedAt(),
                row.getUpdatedAt()
        );
    }

    private BigDecimal calculateRemainingPayable(
            String poStatus,
            BigDecimal totalAmount,
            BigDecimal activePaid,
            BigDecimal netCreditOffset) {
        if (PurchaseOrderStatus.VOIDED.name().equals(poStatus)) {
            return ZERO_MONEY;
        }
        return totalAmount.subtract(activePaid).subtract(netCreditOffset)
                .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
    }

    private String resolvePaymentStatus(
            String poStatus,
            BigDecimal totalAmount,
            BigDecimal reconciledPaid,
            BigDecimal pendingPaid,
            BigDecimal netCreditOffset) {
        if (PurchaseOrderStatus.VOIDED.name().equals(poStatus)) {
            return "VOIDED";
        }
        BigDecimal settled = reconciledPaid.add(netCreditOffset);
        if (settled.compareTo(totalAmount) >= 0) {
            return "PAID";
        }
        BigDecimal totalCovered = settled.add(pendingPaid);
        if (totalCovered.compareTo(BigDecimal.ZERO) == 0) {
            return "UNPAID";
        }
        if (totalCovered.compareTo(totalAmount) >= 0 && pendingPaid.compareTo(BigDecimal.ZERO) > 0) {
            return "PENDING_CONFIRMATION";
        }
        return "PARTIAL";
    }

    private PurchaseOrderItemResponse toItemResponse(PurchaseOrderItemView v) {
        return new PurchaseOrderItemResponse(
                v.getId(),
                v.getSkuId(),
                v.getInternalSkuCode(),
                v.getSpuName(),
                v.getColor(),
                v.getSize(),
                v.getSupplierSkuCode(),
                v.getQuantity(),
                v.getUnitCost(),
                v.getLineAmount()
        );
    }

    private PurchasePaymentResponse toPaymentResponse(PurchasePaymentView v) {
        return new PurchasePaymentResponse(
                v.getId(),
                v.getPaymentNo(),
                v.getPurchaseOrderId(),
                v.getPoNo(),
                v.getSupplierId(),
                v.getSupplierName(),
                v.getPaymentMethod(),
                v.getAmount(),
                v.getStatus(),
                v.getPaidAt(),
                v.getReconciledAt(),
                v.getVoidedAt(),
                v.getNote(),
                v.getCreatedBy(),
                v.getCreatedByName(),
                v.getCreatedAt(),
                v.getUpdatedAt()
        );
    }

    private SupplierCreditLedgerItemResponse toCreditLedgerItemResponse(SupplierCreditLedgerView v) {
        return new SupplierCreditLedgerItemResponse(
                v.getId(),
                v.getSupplierId(),
                v.getEntryType(),
                v.getReferenceType(),
                v.getReferenceId(),
                v.getReferenceNo(),
                v.getAmount(),
                v.getBalanceAfter(),
                v.getNote(),
                v.getCreatedBy(),
                v.getCreatedByName(),
                v.getCreatedAt()
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record PreparedPoItem(
            CreatePurchaseOrderItemRequest request,
            BigDecimal unitCost,
            BigDecimal lineAmount
    ) {
    }
}
