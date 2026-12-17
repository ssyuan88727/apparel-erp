package com.apparel.erp.inventory.service;

import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.sequence.DocumentNumberGenerator;
import com.apparel.erp.common.sequence.DocumentSequenceType;
import com.apparel.erp.inventory.domain.AdjustmentReasonType;
import com.apparel.erp.inventory.domain.InventoryAdjustment;
import com.apparel.erp.inventory.domain.InventoryAdjustmentItem;
import com.apparel.erp.inventory.domain.InventoryAdjustmentItemView;
import com.apparel.erp.inventory.domain.InventoryChangeType;
import com.apparel.erp.inventory.domain.InventoryCostCalculator;
import com.apparel.erp.inventory.domain.InventoryLedger;
import com.apparel.erp.inventory.domain.InventoryReferenceType;
import com.apparel.erp.inventory.domain.SkuInventory;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentItemRequest;
import com.apparel.erp.inventory.dto.CreateInventoryAdjustmentRequest;
import com.apparel.erp.inventory.dto.InventoryAdjustmentItemResponse;
import com.apparel.erp.inventory.dto.InventoryAdjustmentResponse;
import com.apparel.erp.inventory.mapper.InventoryAdjustmentMapper;
import com.apparel.erp.inventory.mapper.InventoryLedgerMapper;
import com.apparel.erp.inventory.mapper.SkuInventoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InventoryAdjustmentService {

    private static final String STATUS_POSTED = "POSTED";

    private final SkuInventoryMapper skuInventoryMapper;
    private final InventoryLedgerMapper inventoryLedgerMapper;
    private final InventoryAdjustmentMapper inventoryAdjustmentMapper;
    private final InventoryCostCalculator inventoryCostCalculator;
    private final DocumentNumberGenerator documentNumberGenerator;

    public PageResponse<InventoryAdjustmentResponse> listAdjustments(
            AdjustmentReasonType reasonType,
            String keyword,
            LocalDate startDate,
            LocalDate endDate,
            Integer page,
            Integer size) {
        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);
        String reasonTypeStr = reasonType != null ? reasonType.name() : null;
        String trimmedKeyword = trimToNull(keyword);

        Instant startUtc = startDate != null
                ? startDate.atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant()
                : null;
        Instant endUtc = endDate != null
                ? endDate.plusDays(1).atStartOfDay(DocumentNumberGenerator.TAIPEI_ZONE).toInstant()
                : null;

        long total = inventoryAdjustmentMapper.countByCondition(reasonTypeStr, trimmedKeyword, startUtc, endUtc);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<InventoryAdjustment> headers = inventoryAdjustmentMapper.selectPageByCondition(
                reasonTypeStr, trimmedKeyword, startUtc, endUtc, offset, normalizedSize);

        List<Long> adjustmentIds = headers.stream().map(InventoryAdjustment::getId).toList();
        Map<Long, List<InventoryAdjustmentItemResponse>> itemsByAdjId = adjustmentIds.isEmpty()
                ? Collections.emptyMap()
                : inventoryAdjustmentMapper.selectItemsByAdjustmentIds(adjustmentIds).stream()
                .collect(Collectors.groupingBy(
                        InventoryAdjustmentItemView::getAdjustmentId,
                        Collectors.mapping(this::toItemResponse, Collectors.toList())
                ));

        List<InventoryAdjustmentResponse> items = headers.stream()
                .map(h -> toAdjustmentResponse(h, itemsByAdjId.getOrDefault(h.getId(), Collections.emptyList())))
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    @Transactional(rollbackFor = Exception.class)
    public InventoryAdjustmentResponse createAndPostAdjustment(
            CreateInventoryAdjustmentRequest request, Long operatorId) {
        // 1. Validate no duplicate skuId in the same adjustment document
        Set<Long> seenSkuIds = new HashSet<>();
        for (CreateInventoryAdjustmentItemRequest item : request.items()) {
            if (!seenSkuIds.add(item.skuId())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "DUPLICATE_SKU_IN_ADJUSTMENT",
                        "同一張庫存調整單禁止重複出現相同 SKU ID：" + item.skuId());
            }
        }

        // 2. Deduplicate and sort skuIds ascending, then acquire UPDLOCK, ROWLOCK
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

        // 3. Pre-validate all items before allocating sequence number or inserting header
        for (CreateInventoryAdjustmentItemRequest itemReq : request.items()) {
            SkuInventory inv = inventoryMap.get(itemReq.skuId());
            if (request.reasonType() == AdjustmentReasonType.SURPLUS) {
                if (inv.getOnHand() == 0 && itemReq.unitCost() == null) {
                    throw new BusinessException(HttpStatus.BAD_REQUEST, "SURPLUS_UNIT_COST_REQUIRED",
                            "SKU (id=" + itemReq.skuId() + ") 目前實際庫存為 0，盤盈/期初開帳強制輸入單位成本");
                }
            } else {
                if (inv.getOnHand() < itemReq.quantity()) {
                    Map<String, Object> detail = new LinkedHashMap<>();
                    detail.put("skuId", itemReq.skuId());
                    detail.put("requiredQty", itemReq.quantity());
                    detail.put("currentOnHand", inv.getOnHand());
                    throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_STOCK",
                            "實際庫存不足，無法執行盤虧/報廢扣減（不可穿底）：SKU id=" + itemReq.skuId(), detail);
                }
            }
        }

        // 4. Create POSTED adjustment header
        String adjustmentNo = documentNumberGenerator.next(DocumentSequenceType.ADJ);
        Instant adjustedAt = request.adjustedAt() != null ? request.adjustedAt().toInstant() : Instant.now();

        InventoryAdjustment header = new InventoryAdjustment();
        header.setAdjustmentNo(adjustmentNo);
        header.setReasonType(request.reasonType().name());
        header.setStatus(STATUS_POSTED);
        header.setAdjustedAt(adjustedAt);
        header.setNote(trimToNull(request.note()));
        header.setCreatedBy(operatorId);
        inventoryAdjustmentMapper.insertHeader(header);

        // 5. Process each item: update sku_inventories + insert adjustment item + append inventory_ledger
        // Strictly never touches AP/AR or supplier_credit_ledger.
        for (CreateInventoryAdjustmentItemRequest itemReq : request.items()) {
            SkuInventory inv = inventoryMap.get(itemReq.skuId());
            int oldOnHand = inv.getOnHand();
            int reserved = inv.getReserved();
            BigDecimal oldAvgCost = inv.getAvgUnitCost();
            int qty = itemReq.quantity();

            int onHandDelta;
            int newOnHand;
            BigDecimal transactionUnitCost;
            BigDecimal newAvgCost;
            InventoryChangeType changeType;

            if (request.reasonType() == AdjustmentReasonType.SURPLUS) {
                if (oldOnHand == 0 && itemReq.unitCost() == null) {
                    throw new BusinessException(HttpStatus.BAD_REQUEST, "SURPLUS_UNIT_COST_REQUIRED",
                            "SKU (id=" + itemReq.skuId() + ") 目前實際庫存為 0，盤盈/期初開帳強制輸入單位成本");
                }
                BigDecimal rawCost = itemReq.unitCost() != null ? itemReq.unitCost() : oldAvgCost;
                transactionUnitCost = rawCost.setScale(
                        InventoryCostCalculator.COST_SCALE, InventoryCostCalculator.ROUNDING);
                newAvgCost = inventoryCostCalculator.calculateWeightedAverageOnInbound(
                        oldOnHand, oldAvgCost, qty, transactionUnitCost);
                onHandDelta = qty;
                newOnHand = oldOnHand + qty;
                changeType = InventoryChangeType.ADJUSTMENT_SURPLUS;
            } else {
                if (oldOnHand < qty) {
                    Map<String, Object> detail = new LinkedHashMap<>();
                    detail.put("skuId", itemReq.skuId());
                    detail.put("requiredQty", qty);
                    detail.put("currentOnHand", oldOnHand);
                    throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_STOCK",
                            "實際庫存不足，無法執行盤虧/報廢扣減（不可穿底）：SKU id=" + itemReq.skuId(), detail);
                }
                onHandDelta = -qty;
                newOnHand = oldOnHand - qty;
                transactionUnitCost = oldAvgCost.setScale(
                        InventoryCostCalculator.COST_SCALE, InventoryCostCalculator.ROUNDING);
                // DEFICIT / SCRAP strictly preserves current avg_unit_cost
                newAvgCost = oldAvgCost;
                changeType = request.reasonType() == AdjustmentReasonType.DEFICIT
                        ? InventoryChangeType.ADJUSTMENT_DEFICIT
                        : InventoryChangeType.ADJUSTMENT_SCRAP;
            }

            inv.setOnHand(newOnHand);
            inv.setAvgUnitCost(newAvgCost);
            skuInventoryMapper.updateInventory(inv);

            InventoryAdjustmentItem adjItem = new InventoryAdjustmentItem();
            adjItem.setAdjustmentId(header.getId());
            adjItem.setSkuId(itemReq.skuId());
            adjItem.setQuantity(qty);
            adjItem.setUnitCostSnapshot(transactionUnitCost);
            adjItem.setNote(trimToNull(itemReq.note()));
            inventoryAdjustmentMapper.insertItem(adjItem);

            InventoryLedger ledger = new InventoryLedger();
            ledger.setSkuId(itemReq.skuId());
            ledger.setChangeType(changeType.name());
            ledger.setReferenceType(InventoryReferenceType.INVENTORY_ADJUSTMENT.name());
            ledger.setReferenceId(header.getId());
            ledger.setOnHandBefore(oldOnHand);
            ledger.setOnHandDelta(onHandDelta);
            ledger.setOnHandAfter(newOnHand);
            ledger.setReservedBefore(reserved);
            ledger.setReservedDelta(0);
            ledger.setReservedAfter(reserved);
            ledger.setAvgUnitCostBefore(oldAvgCost);
            ledger.setTransactionUnitCost(transactionUnitCost);
            ledger.setAvgUnitCostAfter(newAvgCost);
            ledger.setNote(trimToNull(itemReq.note()) != null ? trimToNull(itemReq.note()) : trimToNull(request.note()));
            ledger.setCreatedBy(operatorId);
            inventoryLedgerMapper.insert(ledger);
        }

        InventoryAdjustment savedHeader = inventoryAdjustmentMapper.findById(header.getId()).orElseThrow();
        List<InventoryAdjustmentItemResponse> savedItems = inventoryAdjustmentMapper
                .selectItemsByAdjustmentIds(List.of(header.getId()))
                .stream()
                .map(this::toItemResponse)
                .toList();
        return toAdjustmentResponse(savedHeader, savedItems);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private InventoryAdjustmentItemResponse toItemResponse(InventoryAdjustmentItemView v) {
        return new InventoryAdjustmentItemResponse(
                v.getId(),
                v.getSkuId(),
                v.getInternalSkuCode(),
                v.getSpuName(),
                v.getColor(),
                v.getSize(),
                v.getQuantity(),
                v.getUnitCostSnapshot(),
                v.getNote()
        );
    }

    private InventoryAdjustmentResponse toAdjustmentResponse(
            InventoryAdjustment h, List<InventoryAdjustmentItemResponse> items) {
        return new InventoryAdjustmentResponse(
                h.getId(),
                h.getAdjustmentNo(),
                h.getReasonType(),
                h.getStatus(),
                h.getAdjustedAt(),
                h.getNote(),
                h.getCreatedBy(),
                h.getCreatedAt(),
                items
        );
    }
}
