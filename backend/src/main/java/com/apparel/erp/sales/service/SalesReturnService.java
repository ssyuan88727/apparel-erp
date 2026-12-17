package com.apparel.erp.sales.service;

import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.common.sequence.DocumentNumberGenerator;
import com.apparel.erp.inventory.domain.InventoryChangeType;
import com.apparel.erp.inventory.domain.InventoryCostCalculator;
import com.apparel.erp.inventory.domain.InventoryLedger;
import com.apparel.erp.inventory.domain.InventoryReferenceType;
import com.apparel.erp.inventory.domain.SkuInventory;
import com.apparel.erp.inventory.mapper.InventoryLedgerMapper;
import com.apparel.erp.inventory.mapper.SkuInventoryMapper;
import com.apparel.erp.sales.domain.SalesReturn;
import com.apparel.erp.sales.domain.SalesReturnItem;
import com.apparel.erp.sales.domain.SalesReturnItemView;
import com.apparel.erp.sales.domain.SalesReturnStatus;
import com.apparel.erp.sales.domain.SalesReturnSummaryRow;
import com.apparel.erp.sales.dto.InspectSalesReturnItemRequest;
import com.apparel.erp.sales.dto.InspectSalesReturnRequest;
import com.apparel.erp.sales.dto.SalesReturnItemResponse;
import com.apparel.erp.sales.dto.SalesReturnResponse;
import com.apparel.erp.sales.mapper.SalesReturnMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SalesReturnService {

    private final SalesReturnMapper salesReturnMapper;
    private final SkuInventoryMapper skuInventoryMapper;
    private final InventoryLedgerMapper inventoryLedgerMapper;
    private final InventoryCostCalculator inventoryCostCalculator;

    public PageResponse<SalesReturnResponse> listSalesReturns(
            SalesReturnStatus status,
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

        long total = salesReturnMapper.countByCondition(statusStr, trimmedKeyword, startUtc, endUtc);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<SalesReturnSummaryRow> headers = salesReturnMapper.selectPageByCondition(
                statusStr, trimmedKeyword, startUtc, endUtc, offset, normalizedSize);

        List<Long> returnIds = headers.stream().map(SalesReturnSummaryRow::getId).toList();
        Map<Long, List<SalesReturnItemResponse>> itemsByReturnId = returnIds.isEmpty()
                ? Collections.emptyMap()
                : salesReturnMapper.selectItemViewsByReturnIds(returnIds).stream()
                .collect(Collectors.groupingBy(
                        SalesReturnItemView::getSalesReturnId,
                        Collectors.mapping(SalesReturnService::toReturnItemResponse, Collectors.toList())
                ));

        List<SalesReturnResponse> items = headers.stream()
                .map(h -> toReturnResponse(h, itemsByReturnId.getOrDefault(h.getId(), Collections.emptyList())))
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    /**
     * Manual warehouse inspection and completion of a sales return.
     * Strict global deadlock-prevention lock order:
     *   Layer 2: sales_returns (UPDLOCK, ROWLOCK)
     *   Layer 3: sku_inventories (sorted by sku_id ASC, UPDLOCK, ROWLOCK) for items with good_qty > 0
     */
    @Transactional(rollbackFor = Exception.class)
    public SalesReturnResponse inspectSalesReturn(
            Long returnId,
            InspectSalesReturnRequest request,
            Long operatorId) {
        // Layer 2: lock target sales_returns row before checking status
        SalesReturn salesReturn = salesReturnMapper.selectByIdForUpdate(returnId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SALES_RETURN_NOT_FOUND",
                        "找不到指定的銷貨退回單：" + returnId));

        if (!SalesReturnStatus.PENDING_INSPECTION.name().equals(salesReturn.getStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, "SALES_RETURN_ALREADY_COMPLETED",
                    "該銷貨退回單已完成驗收結案，禁止重複驗收或修改：" + salesReturn.getReturnNo());
        }

        List<SalesReturnItem> existingItems = salesReturnMapper.selectItemsByReturnId(returnId);
        if (existingItems.isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "SALES_RETURN_ITEMS_EMPTY",
                    "銷貨退回單缺少明細資料：" + salesReturn.getReturnNo());
        }

        Map<Long, SalesReturnItem> existingItemMap = new LinkedHashMap<>();
        for (SalesReturnItem item : existingItems) {
            existingItemMap.put(item.getId(), item);
        }

        // Validate request items cover every existing item exactly once
        Map<Long, InspectSalesReturnItemRequest> reqByItemId = new HashMap<>();
        for (InspectSalesReturnItemRequest reqItem : request.items()) {
            if (!existingItemMap.containsKey(reqItem.itemId())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "SALES_RETURN_ITEM_NOT_FOUND",
                        "銷貨退回單明細 ID 不屬於此單據：" + reqItem.itemId());
            }
            if (reqByItemId.putIfAbsent(reqItem.itemId(), reqItem) != null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "DUPLICATE_SALES_RETURN_ITEM",
                        "驗收請求包含重複的銷退明細 ID：" + reqItem.itemId());
            }
        }
        if (reqByItemId.size() != existingItemMap.size()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INCOMPLETE_INSPECTION_ITEMS",
                    "驗收請求必須包含該銷貨退回單的所有明細項目");
        }

        // Validate quantities and defective disposition rules
        Set<Long> goodSkuIdSet = new HashSet<>();
        List<PreparedInspectionLine> preparedLines = new ArrayList<>(existingItems.size());

        for (SalesReturnItem item : existingItems) {
            InspectSalesReturnItemRequest reqItem = reqByItemId.get(item.getId());
            int goodQty = reqItem.goodQty();
            int defectiveQty = reqItem.defectiveQty();
            int returnQty = item.getReturnQty();

            if (goodQty < 0 || defectiveQty < 0) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_INSPECTION_QUANTITY",
                        String.format("銷退明細 ID %d 良品(%d)與瑕疵品(%d)數量皆不可小於 0",
                                item.getId(), goodQty, defectiveQty));
            }
            if (goodQty + defectiveQty != returnQty) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_INSPECTION_QUANTITY",
                        String.format("銷退明細 ID %d 驗收數量總和不符：良品(%d) + 瑕疵品(%d) 必須等於退貨數量(%d)",
                                item.getId(), goodQty, defectiveQty, returnQty));
            }
            if (defectiveQty > 0 && reqItem.defectiveDisposition() == null) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "MISSING_DEFECTIVE_DISPOSITION",
                        "銷退明細 ID " + item.getId() + " 瑕疵品數量大於 0，必須指定處置方式（SCRAP 或 PENDING_SUPPLIER_RETURN）");
            }
            if (defectiveQty == 0 && reqItem.defectiveDisposition() != null) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "UNEXPECTED_DEFECTIVE_DISPOSITION",
                        "銷退明細 ID " + item.getId() + " 瑕疵品數量為 0 時不可指定處置方式");
            }

            if (goodQty > 0) {
                goodSkuIdSet.add(item.getSkuId());
            }
            preparedLines.add(new PreparedInspectionLine(
                    item,
                    goodQty,
                    defectiveQty,
                    reqItem.defectiveDisposition() != null ? reqItem.defectiveDisposition().name() : null));
        }

        // Layer 3: lock sku_inventories in ascending sku_id order for good_qty > 0 items only
        Map<Long, SkuInventory> inventoryMap = new LinkedHashMap<>();
        if (!goodSkuIdSet.isEmpty()) {
            List<Long> sortedGoodSkuIds = goodSkuIdSet.stream().sorted().toList();
            for (SkuInventory inv : skuInventoryMapper.selectBySkuIdsOrderBySkuIdAscForUpdate(sortedGoodSkuIds)) {
                inventoryMap.put(inv.getSkuId(), inv);
            }
            for (Long skuId : sortedGoodSkuIds) {
                if (!inventoryMap.containsKey(skuId)) {
                    throw new BusinessException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND",
                            "找不到對應的 SKU 庫存紀錄：" + skuId);
                }
            }
        }

        // Apply inspection updates: good items re-enter on_hand at original_unit_cost; defective items never touch on_hand
        for (PreparedInspectionLine line : preparedLines) {
            SalesReturnItem item = line.item();
            salesReturnMapper.updateItemInspection(
                    item.getId(), line.goodQty(), line.defectiveQty(), line.defectiveDisposition());

            if (line.goodQty() > 0) {
                SkuInventory inv = inventoryMap.get(item.getSkuId());
                int oldOnHand = inv.getOnHand();
                int reserved = inv.getReserved();
                BigDecimal oldAvgCost = inv.getAvgUnitCost();
                BigDecimal originalUnitCost = item.getOriginalUnitCost();

                BigDecimal newAvgCost = inventoryCostCalculator.calculateWeightedAverageOnInbound(
                        oldOnHand, oldAvgCost, line.goodQty(), originalUnitCost);
                int newOnHand = oldOnHand + line.goodQty();

                inv.setOnHand(newOnHand);
                inv.setAvgUnitCost(newAvgCost);
                skuInventoryMapper.updateInventory(inv);

                InventoryLedger ledger = new InventoryLedger();
                ledger.setSkuId(item.getSkuId());
                ledger.setChangeType(InventoryChangeType.SALES_RETURN_GOOD_IN.name());
                ledger.setReferenceType(InventoryReferenceType.SALES_RETURN.name());
                ledger.setReferenceId(salesReturn.getId());
                ledger.setOnHandBefore(oldOnHand);
                ledger.setOnHandDelta(line.goodQty());
                ledger.setOnHandAfter(newOnHand);
                ledger.setReservedBefore(reserved);
                ledger.setReservedDelta(0);
                ledger.setReservedAfter(reserved);
                ledger.setAvgUnitCostBefore(oldAvgCost);
                ledger.setTransactionUnitCost(originalUnitCost);
                ledger.setAvgUnitCostAfter(newAvgCost);
                ledger.setNote("銷貨退回驗收良品入庫：" + salesReturn.getReturnNo());
                ledger.setCreatedBy(operatorId);
                inventoryLedgerMapper.insert(ledger);
            }
        }

        String updatedNote = request.note() != null ? trimToNull(request.note()) : salesReturn.getNote();
        salesReturnMapper.markCompleted(returnId, Instant.now(), operatorId, updatedNote);

        SalesReturnSummaryRow summary = salesReturnMapper.findSummaryById(returnId)
                .orElseThrow(() -> new IllegalStateException("Failed to reload completed sales return: " + returnId));
        List<SalesReturnItemResponse> itemResponses = salesReturnMapper
                .selectItemViewsByReturnIds(List.of(returnId))
                .stream()
                .map(SalesReturnService::toReturnItemResponse)
                .toList();
        return toReturnResponse(summary, itemResponses);
    }

    static SalesReturnResponse toReturnResponse(
            SalesReturnSummaryRow row,
            List<SalesReturnItemResponse> items) {
        return new SalesReturnResponse(
                row.getId(),
                row.getReturnNo(),
                row.getSalesOrderId(),
                row.getPlatformOrderNo(),
                row.getStatus(),
                toOffsetDateTime(row.getInspectedAt()),
                row.getInspectedBy(),
                row.getInspectedByName(),
                row.getNote(),
                row.getTotalReturnQty(),
                row.getTotalGoodQty(),
                row.getTotalDefectiveQty(),
                toOffsetDateTime(row.getCreatedAt()),
                toOffsetDateTime(row.getUpdatedAt()),
                items
        );
    }

    static SalesReturnItemResponse toReturnItemResponse(SalesReturnItemView item) {
        return new SalesReturnItemResponse(
                item.getId(),
                item.getSalesOrderItemId(),
                item.getSkuId(),
                item.getInternalSkuCode(),
                item.getSpuName(),
                item.getColor(),
                item.getSize(),
                item.getShopeeItemModelCode(),
                item.getShopeeItemName(),
                item.getReturnQty(),
                item.getGoodQty(),
                item.getDefectiveQty(),
                item.getDefectiveDisposition(),
                item.getOriginalUnitCost()
        );
    }

    private static OffsetDateTime toOffsetDateTime(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record PreparedInspectionLine(
            SalesReturnItem item,
            int goodQty,
            int defectiveQty,
            String defectiveDisposition
    ) {
    }
}
