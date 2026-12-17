package com.apparel.erp.purchasing.service;

import com.apparel.erp.catalog.domain.Sku;
import com.apparel.erp.catalog.mapper.SkuMapper;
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
import com.apparel.erp.purchasing.domain.PurchaseReturn;
import com.apparel.erp.purchasing.domain.PurchaseReturnItem;
import com.apparel.erp.purchasing.domain.PurchaseReturnItemView;
import com.apparel.erp.purchasing.domain.PurchaseReturnView;
import com.apparel.erp.purchasing.domain.SupplierCreditEntryType;
import com.apparel.erp.purchasing.domain.SupplierCreditLedger;
import com.apparel.erp.purchasing.domain.SupplierCreditReferenceType;
import com.apparel.erp.purchasing.dto.CreatePurchaseReturnItemRequest;
import com.apparel.erp.purchasing.dto.CreatePurchaseReturnRequest;
import com.apparel.erp.purchasing.dto.PurchaseReturnItemResponse;
import com.apparel.erp.purchasing.dto.PurchaseReturnResponse;
import com.apparel.erp.purchasing.mapper.PurchaseReturnMapper;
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
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PurchaseReturnService {

    private static final String STATUS_POSTED = "POSTED";
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(
            InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

    private final SupplierMapper supplierMapper;
    private final SkuMapper skuMapper;
    private final SkuInventoryMapper skuInventoryMapper;
    private final InventoryLedgerMapper inventoryLedgerMapper;
    private final PurchaseReturnMapper purchaseReturnMapper;
    private final SupplierCreditLedgerMapper supplierCreditLedgerMapper;
    private final CostVarianceMapper costVarianceMapper;
    private final InventoryCostCalculator inventoryCostCalculator;
    private final DocumentNumberGenerator documentNumberGenerator;

    public PageResponse<PurchaseReturnResponse> listPurchaseReturns(
            Long supplierId,
            String keyword,
            LocalDate startDate,
            LocalDate endDate,
            Integer page,
            Integer size) {
        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);
        String trimmedKeyword = trimToNull(keyword);

        Instant startUtc = startDate != null
                ? startDate.atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant()
                : null;
        Instant endUtc = endDate != null
                ? endDate.plusDays(1).atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant()
                : null;

        long total = purchaseReturnMapper.countByCondition(supplierId, trimmedKeyword, startUtc, endUtc);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<PurchaseReturnView> headers = purchaseReturnMapper.selectPageByCondition(
                supplierId, trimmedKeyword, startUtc, endUtc, offset, normalizedSize);

        List<Long> returnIds = headers.stream().map(PurchaseReturnView::getId).toList();
        Map<Long, List<PurchaseReturnItemResponse>> itemsByReturnId = returnIds.isEmpty()
                ? Collections.emptyMap()
                : purchaseReturnMapper.selectItemsByReturnIds(returnIds).stream()
                .collect(Collectors.groupingBy(
                        PurchaseReturnItemView::getPurchaseReturnId,
                        Collectors.mapping(this::toItemResponse, Collectors.toList())
                ));

        List<PurchaseReturnResponse> items = headers.stream()
                .map(h -> toReturnResponse(h, itemsByReturnId.getOrDefault(h.getId(), Collections.emptyList())))
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    /**
     * Creates and posts a supplier purchase return.
     * Strict lock order: Layer 1 (suppliers) -> Layer 3 (sku_inventories sorted by sku_id ASC).
     * Deducts on_hand preserving avg_unit_cost, credits supplier_credit_ledger (if refund > 0),
     * and records PURCHASE_RETURN_VARIANCE in cost_variances when variance != 0.
     */
    @Transactional(rollbackFor = Exception.class)
    public PurchaseReturnResponse createAndPostPurchaseReturn(
            CreatePurchaseReturnRequest request, Long operatorId) {
        // 1. Validate no duplicate skuId in the same purchase return
        Set<Long> seenSkuIds = new HashSet<>();
        for (CreatePurchaseReturnItemRequest item : request.items()) {
            if (!seenSkuIds.add(item.skuId())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "DUPLICATE_SKU_IN_PURCHASE_RETURN",
                        "同一張廠商退貨單禁止重複出現相同 SKU ID：" + item.skuId());
            }
        }

        // Layer 1: lock suppliers before mutating supplier_credit_ledger
        supplierMapper.selectByIdForUpdate(request.supplierId())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SUPPLIER_NOT_FOUND",
                        "找不到指定的廠商：" + request.supplierId()));

        // Layer 3: deduplicate and sort skuIds ASC, then lock sku_inventories with UPDLOCK, ROWLOCK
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

        Map<Long, String> skuCodeMap = skuMapper.selectByIds(sortedSkuIds).stream()
                .collect(Collectors.toMap(Sku::getId, Sku::getInternalSkuCode));

        // 2. Validate stock sufficiency for all items before making any writes
        List<Map<String, Object>> shortages = new ArrayList<>();
        for (CreatePurchaseReturnItemRequest itemReq : request.items()) {
            SkuInventory inv = inventoryMap.get(itemReq.skuId());
            if (inv.getOnHand() < itemReq.quantity()) {
                Map<String, Object> detail = new LinkedHashMap<>();
                detail.put("skuId", itemReq.skuId());
                detail.put("internalSkuCode", skuCodeMap.get(itemReq.skuId()));
                detail.put("requiredQty", itemReq.quantity());
                detail.put("currentOnHand", inv.getOnHand());
                shortages.add(detail);
            }
        }
        if (!shortages.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "PURCHASE_RETURN_INSUFFICIENT_STOCK",
                    "廠商退貨失敗：部分 SKU 實際庫存不足，無法穿底扣減。", shortages);
        }

        // 3. Calculate total refund amount, total deducted inventory cost (at current avg_unit_cost), and variance
        BigDecimal totalCreditRefund = ZERO_MONEY;
        BigDecimal totalDeductedCost = ZERO_MONEY;
        List<PreparedReturnItem> preparedItems = new ArrayList<>(request.items().size());
        for (CreatePurchaseReturnItemRequest itemReq : request.items()) {
            SkuInventory inv = inventoryMap.get(itemReq.skuId());
            BigDecimal currentAvgCost = inv.getAvgUnitCost();
            BigDecimal scaledRefund = itemReq.refundAmount().setScale(
                    InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
            BigDecimal itemDeductedCost = inventoryCostCalculator.calculateTotalCost(
                    itemReq.quantity(), currentAvgCost);
            totalCreditRefund = totalCreditRefund.add(scaledRefund);
            totalDeductedCost = totalDeductedCost.add(itemDeductedCost);
            preparedItems.add(new PreparedReturnItem(itemReq, currentAvgCost, scaledRefund));
        }
        totalCreditRefund = totalCreditRefund.setScale(
                InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        totalDeductedCost = totalDeductedCost.setScale(
                InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
        BigDecimal varianceAmount = inventoryCostCalculator.calculateVariance(totalCreditRefund, totalDeductedCost);

        // 4. Generate PR number and insert POSTED purchase return header
        String returnNo = documentNumberGenerator.next(DocumentSequenceType.PR);
        Instant returnedAt = request.returnedAt() != null ? request.returnedAt().toInstant() : Instant.now();
        String trimmedNote = trimToNull(request.note());

        PurchaseReturn pr = new PurchaseReturn();
        pr.setReturnNo(returnNo);
        pr.setSupplierId(request.supplierId());
        pr.setStatus(STATUS_POSTED);
        pr.setCreditRefundAmount(totalCreditRefund);
        pr.setDeductedInventoryCost(totalDeductedCost);
        pr.setReturnedAt(returnedAt);
        pr.setNote(trimmedNote);
        pr.setCreatedBy(operatorId);
        purchaseReturnMapper.insertHeader(pr);

        // 5. Insert items, deduct on_hand preserving avg_unit_cost, append PURCHASE_RETURN_OUT ledger
        for (PreparedReturnItem prepared : preparedItems) {
            CreatePurchaseReturnItemRequest itemReq = prepared.request();
            SkuInventory inv = inventoryMap.get(itemReq.skuId());
            int oldOnHand = inv.getOnHand();
            int reserved = inv.getReserved();
            int qty = itemReq.quantity();
            int newOnHand = oldOnHand - qty;
            BigDecimal currentAvgCost = prepared.unitCostSnapshot();

            PurchaseReturnItem prItem = new PurchaseReturnItem();
            prItem.setPurchaseReturnId(pr.getId());
            prItem.setSkuId(itemReq.skuId());
            prItem.setQuantity(qty);
            prItem.setUnitCostSnapshot(currentAvgCost);
            prItem.setRefundAmount(prepared.refundAmount());
            purchaseReturnMapper.insertItem(prItem);

            inv.setOnHand(newOnHand);
            skuInventoryMapper.updateInventory(inv);

            InventoryLedger ledger = new InventoryLedger();
            ledger.setSkuId(itemReq.skuId());
            ledger.setChangeType(InventoryChangeType.PURCHASE_RETURN_OUT.name());
            ledger.setReferenceType(InventoryReferenceType.PURCHASE_RETURN.name());
            ledger.setReferenceId(pr.getId());
            ledger.setOnHandBefore(oldOnHand);
            ledger.setOnHandDelta(-qty);
            ledger.setOnHandAfter(newOnHand);
            ledger.setReservedBefore(reserved);
            ledger.setReservedDelta(0);
            ledger.setReservedAfter(reserved);
            ledger.setAvgUnitCostBefore(currentAvgCost);
            ledger.setTransactionUnitCost(currentAvgCost);
            ledger.setAvgUnitCostAfter(currentAvgCost);
            ledger.setNote(trimmedNote != null ? trimmedNote : "廠商退貨出庫 (" + returnNo + ")");
            ledger.setCreatedBy(operatorId);
            inventoryLedgerMapper.insert(ledger);
        }

        // 6. Append PURCHASE_RETURN (+) to immutable supplier_credit_ledger when refund > 0
        if (totalCreditRefund.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal currentBalance = supplierCreditLedgerMapper
                    .findLatestBalanceBySupplierId(request.supplierId())
                    .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
            BigDecimal newBalance = currentBalance.add(totalCreditRefund)
                    .setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

            SupplierCreditLedger creditEntry = new SupplierCreditLedger();
            creditEntry.setSupplierId(request.supplierId());
            creditEntry.setEntryType(SupplierCreditEntryType.PURCHASE_RETURN.name());
            creditEntry.setReferenceType(SupplierCreditReferenceType.PURCHASE_RETURN.name());
            creditEntry.setReferenceId(pr.getId());
            creditEntry.setAmount(totalCreditRefund);
            creditEntry.setBalanceAfter(newBalance);
            creditEntry.setNote(trimmedNote != null ? trimmedNote : "廠商退貨轉入儲值金 (" + returnNo + ")");
            creditEntry.setCreatedBy(operatorId);
            supplierCreditLedgerMapper.insert(creditEntry);
        }

        // 7. Record PURCHASE_RETURN_VARIANCE when variance != 0
        if (varianceAmount.compareTo(BigDecimal.ZERO) != 0) {
            CostVariance variance = new CostVariance();
            variance.setVarianceType(CostVarianceType.PURCHASE_RETURN_VARIANCE.name());
            variance.setReferenceType(CostVarianceReferenceType.PURCHASE_RETURN.name());
            variance.setReferenceId(pr.getId());
            variance.setVarianceAmount(varianceAmount);
            variance.setOccurredAt(returnedAt);
            variance.setNote(trimmedNote != null ? trimmedNote : "廠商退貨價差 (" + returnNo + ")");
            variance.setCreatedBy(operatorId);
            costVarianceMapper.insert(variance);
        }

        PurchaseReturnView savedHeader = purchaseReturnMapper.findViewById(pr.getId()).orElseThrow();
        List<PurchaseReturnItemResponse> savedItems = purchaseReturnMapper
                .selectItemsByReturnIds(List.of(pr.getId()))
                .stream()
                .map(this::toItemResponse)
                .toList();
        return toReturnResponse(savedHeader, savedItems);
    }

    private PurchaseReturnItemResponse toItemResponse(PurchaseReturnItemView v) {
        return new PurchaseReturnItemResponse(
                v.getId(),
                v.getSkuId(),
                v.getInternalSkuCode(),
                v.getSpuName(),
                v.getColor(),
                v.getSize(),
                v.getQuantity(),
                v.getUnitCostSnapshot(),
                v.getRefundAmount()
        );
    }

    private PurchaseReturnResponse toReturnResponse(
            PurchaseReturnView h, List<PurchaseReturnItemResponse> items) {
        BigDecimal varianceAmount = inventoryCostCalculator.calculateVariance(
                h.getCreditRefundAmount(), h.getDeductedInventoryCost());
        return new PurchaseReturnResponse(
                h.getId(),
                h.getReturnNo(),
                h.getSupplierId(),
                h.getSupplierCode(),
                h.getSupplierName(),
                h.getStatus(),
                h.getCreditRefundAmount(),
                h.getDeductedInventoryCost(),
                varianceAmount,
                h.getReturnedAt(),
                h.getNote(),
                h.getCreatedBy(),
                h.getCreatedByName(),
                h.getCreatedAt(),
                items
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record PreparedReturnItem(
            CreatePurchaseReturnItemRequest request,
            BigDecimal unitCostSnapshot,
            BigDecimal refundAmount
    ) {
    }
}
