package com.apparel.erp.sales.service;

import com.apparel.erp.catalog.domain.Sku;
import com.apparel.erp.catalog.mapper.SkuMapper;
import com.apparel.erp.common.exception.BatchImportValidationException;
import com.apparel.erp.common.exception.BatchImportValidationException.StockShortageError;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.sequence.DocumentNumberGenerator;
import com.apparel.erp.common.sequence.DocumentSequenceType;
import com.apparel.erp.inventory.domain.InventoryChangeType;
import com.apparel.erp.inventory.domain.InventoryCostCalculator;
import com.apparel.erp.inventory.domain.InventoryLedger;
import com.apparel.erp.inventory.domain.InventoryReferenceType;
import com.apparel.erp.inventory.domain.SalesOrderFeeSnapshot;
import com.apparel.erp.inventory.domain.SkuInventory;
import com.apparel.erp.inventory.mapper.InventoryLedgerMapper;
import com.apparel.erp.inventory.mapper.SkuInventoryMapper;
import com.apparel.erp.sales.domain.SalesOrder;
import com.apparel.erp.sales.domain.SalesOrderItem;
import com.apparel.erp.sales.domain.SalesOrderStatus;
import com.apparel.erp.sales.domain.SalesReturn;
import com.apparel.erp.sales.domain.SalesReturnItem;
import com.apparel.erp.sales.domain.SalesReturnStatus;
import com.apparel.erp.sales.dto.ShopeeImportSummaryResponse;
import com.apparel.erp.sales.mapper.SalesOrderMapper;
import com.apparel.erp.sales.mapper.SalesReturnMapper;
import com.apparel.erp.sales.service.ParsedShopeeImportBatch.ParsedOrder;
import com.apparel.erp.sales.service.ParsedShopeeImportBatch.ParsedOrderItem;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Phase 2 of Shopee Excel two-phase import:
 * Single atomic @Transactional(rollbackFor = Exception.class) execution.
 * Locks sku_inventories in ascending sku_id order, applies the order state machine,
 * collects ALL stock shortages across the entire batch before throwing BatchImportValidationException
 * to guarantee all-or-nothing rollback.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShopeeImportPhase2Executor {

    public static final String PHASE_2_INSUFFICIENT_STOCK = "PHASE_2_INSUFFICIENT_STOCK";
    private static final int BATCH_QUERY_CHUNK_SIZE = 500;
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(
            InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);

    private final SalesOrderMapper salesOrderMapper;
    private final SalesReturnMapper salesReturnMapper;
    private final SkuInventoryMapper skuInventoryMapper;
    private final SkuMapper skuMapper;
    private final InventoryLedgerMapper inventoryLedgerMapper;
    private final InventoryCostCalculator inventoryCostCalculator;
    private final DocumentNumberGenerator documentNumberGenerator;

    @Transactional(rollbackFor = Exception.class)
    public ShopeeImportSummaryResponse executeBatch(ParsedShopeeImportBatch batch, Long operatorId) {
        List<ParsedOrder> orders = batch.orders();
        if (orders.isEmpty()) {
            return new ShopeeImportSummaryResponse(0, 0, 0, 0, batch.ignoredUnpaidOrders(), 0);
        }

        // 1. Layer 2: Lock existing sales_orders in ascending platform_order_no order (UPDLOCK, ROWLOCK)
        //    to prevent concurrent duplicate imports from reading stale status/returned_quantity (TOCTOU)
        List<String> sortedOrderNos = orders.stream()
                .map(ParsedOrder::platformOrderNo)
                .distinct()
                .sorted()
                .toList();
        Map<String, SalesOrder> existingOrderByNo = fetchExistingOrdersForUpdateInChunks(sortedOrderNos);
        Map<Long, List<SalesOrderItem>> existingItemsByOrderId = fetchExistingItemsInChunks(existingOrderByNo.values());

        // 2. Collect ALL involved sku_ids (both incoming and existing items), deduplicate, sort ASC, and lock
        Set<Long> skuIdSet = new HashSet<>();
        for (ParsedOrder order : orders) {
            for (ParsedOrderItem item : order.items()) {
                skuIdSet.add(item.skuId());
            }
        }
        for (List<SalesOrderItem> existingItems : existingItemsByOrderId.values()) {
            for (SalesOrderItem item : existingItems) {
                skuIdSet.add(item.getSkuId());
            }
        }

        List<Long> sortedSkuIds = skuIdSet.stream().sorted().toList();
        Map<Long, SkuInventory> inventoryMap = lockInventoriesInAscendingChunks(sortedSkuIds);
        Map<Long, String> skuCodeMap = fetchSkuCodesInChunks(sortedSkuIds);

        for (Long skuId : sortedSkuIds) {
            if (!inventoryMap.containsKey(skuId)) {
                throw new BusinessException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND",
                        "找不到對應的 SKU 庫存紀錄：" + skuId);
            }
        }

        // 3. Process all orders; DO NOT abort on first stock shortage — collect ALL shortages across the batch
        List<StockShortageError> shortages = new ArrayList<>();
        int createdOrders = 0;
        int updatedOrders = 0;
        int skippedOrders = 0;
        int salesReturnsCreated = 0;

        for (ParsedOrder parsedOrder : orders) {
            SalesOrder existing = existingOrderByNo.get(parsedOrder.platformOrderNo());
            if (existing == null) {
                ProcessResult result = handleNewOrder(parsedOrder, inventoryMap, skuCodeMap, shortages, operatorId);
                createdOrders += result.created();
                salesReturnsCreated += result.salesReturnsCreated();
            } else {
                List<SalesOrderItem> existingItems = existingItemsByOrderId.getOrDefault(existing.getId(), List.of());
                ProcessResult result = handleExistingOrder(
                        existing, existingItems, parsedOrder, inventoryMap, skuCodeMap, shortages, operatorId);
                updatedOrders += result.updated();
                skippedOrders += result.skipped();
                salesReturnsCreated += result.salesReturnsCreated();
            }
        }

        // 4. All-or-Nothing atomicity: if ANY shortage occurred anywhere in this batch, throw to rollback all changes
        if (!shortages.isEmpty()) {
            throw new BatchImportValidationException(
                    PHASE_2_INSUFFICIENT_STOCK,
                    "整批匯入已全數回滾（未寫入任何資料），請補齊以下缺貨 SKU 庫存後重新匯入。",
                    List.of(),
                    List.of(),
                    shortages);
        }

        return new ShopeeImportSummaryResponse(
                orders.size(),
                createdOrders,
                updatedOrders,
                skippedOrders,
                batch.ignoredUnpaidOrders(),
                salesReturnsCreated,
                batch.manualReviewOrders());
    }

    private ProcessResult handleNewOrder(
            ParsedOrder parsed,
            Map<Long, SkuInventory> inventoryMap,
            Map<Long, String> skuCodeMap,
            List<StockShortageError> shortages,
            Long operatorId) {
        return switch (parsed.status()) {
            case TO_SHIP, SHIPPING -> {
                SalesOrder header = buildHeaderEntity(parsed, null, null);
                salesOrderMapper.insertHeader(header);

                for (ParsedOrderItem item : parsed.items()) {
                    SalesOrderItem itemEntity = new SalesOrderItem();
                    itemEntity.setSalesOrderId(header.getId());
                    itemEntity.setSkuId(item.skuId());
                    itemEntity.setShopeeItemModelCode(item.shopeeItemModelCode());
                    itemEntity.setShopeeItemName(item.shopeeItemName());
                    itemEntity.setQuantity(item.quantity());
                    // Non-COMPLETED orders never trigger returns; store 0 so future transition to COMPLETED detects full delta
                    itemEntity.setReturnedQuantity(0);
                    itemEntity.setUnitPrice(item.unitPrice());
                    itemEntity.setUnitCostSnapshot(null);
                    salesOrderMapper.insertItem(itemEntity);

                    SkuInventory inv = inventoryMap.get(item.skuId());
                    int onHand = inv.getOnHand();
                    int reservedBefore = inv.getReserved();
                    int reservedAfter = reservedBefore + item.quantity();
                    inv.setReserved(reservedAfter);
                    skuInventoryMapper.updateInventory(inv);

                    appendLedger(
                            item.skuId(),
                            InventoryChangeType.SALES_RESERVE,
                            InventoryReferenceType.SALES_ORDER,
                            header.getId(),
                            onHand, 0, onHand,
                            reservedBefore, item.quantity(), reservedAfter,
                            inv.getAvgUnitCost(), inv.getAvgUnitCost(), inv.getAvgUnitCost(),
                            "蝦皮匯入新單鎖定庫存：" + parsed.platformOrderNo(),
                            operatorId);
                }
                yield new ProcessResult(1, 0, 0, 0);
            }
            case CANCELLED -> {
                SalesOrder header = buildHeaderEntity(parsed, null, null);
                salesOrderMapper.insertHeader(header);

                for (ParsedOrderItem item : parsed.items()) {
                    SalesOrderItem itemEntity = new SalesOrderItem();
                    itemEntity.setSalesOrderId(header.getId());
                    itemEntity.setSkuId(item.skuId());
                    itemEntity.setShopeeItemModelCode(item.shopeeItemModelCode());
                    itemEntity.setShopeeItemName(item.shopeeItemName());
                    itemEntity.setQuantity(item.quantity());
                    itemEntity.setReturnedQuantity(0);
                    itemEntity.setUnitPrice(item.unitPrice());
                    itemEntity.setUnitCostSnapshot(null);
                    salesOrderMapper.insertItem(itemEntity);
                }
                // CANCELLED: no inventory change and strictly NO sales return
                yield new ProcessResult(1, 0, 0, 0);
            }
            case COMPLETED -> {
                // Pre-check stock for all items of this order (summed by skuId in case multiple Shopee codes map to same SKU)
                Map<Long, Integer> requiredBySku = new LinkedHashMap<>();
                for (ParsedOrderItem item : parsed.items()) {
                    requiredBySku.merge(item.skuId(), item.quantity(), Integer::sum);
                }
                if (!checkStockSufficiency(parsed.platformOrderNo(), requiredBySku, inventoryMap, skuCodeMap, shortages)) {
                    yield new ProcessResult(0, 0, 0, 0);
                }

                // Step 1: insert order header, deduct on_hand, lock unit_cost_snapshot, recognize COGS & gross_profit
                SalesOrder header = buildHeaderEntity(parsed, null, null);
                salesOrderMapper.insertHeader(header);

                BigDecimal totalCogs = ZERO_MONEY;
                List<PendingReturnLine> returnLines = new ArrayList<>();

                for (ParsedOrderItem item : parsed.items()) {
                    SkuInventory inv = inventoryMap.get(item.skuId());
                    BigDecimal costSnapshot = inv.getAvgUnitCost().setScale(
                            InventoryCostCalculator.COST_SCALE, InventoryCostCalculator.ROUNDING);
                    int onHandBefore = inv.getOnHand();
                    int onHandAfter = onHandBefore - item.quantity();
                    int reserved = inv.getReserved();
                    inv.setOnHand(onHandAfter);
                    skuInventoryMapper.updateInventory(inv);

                    BigDecimal lineCogs = inventoryCostCalculator.calculateTotalCost(item.quantity(), costSnapshot);
                    totalCogs = totalCogs.add(lineCogs);

                    SalesOrderItem itemEntity = new SalesOrderItem();
                    itemEntity.setSalesOrderId(header.getId());
                    itemEntity.setSkuId(item.skuId());
                    itemEntity.setShopeeItemModelCode(item.shopeeItemModelCode());
                    itemEntity.setShopeeItemName(item.shopeeItemName());
                    itemEntity.setQuantity(item.quantity());
                    itemEntity.setReturnedQuantity(item.returnedQuantity());
                    itemEntity.setUnitPrice(item.unitPrice());
                    itemEntity.setUnitCostSnapshot(costSnapshot);
                    salesOrderMapper.insertItem(itemEntity);

                    appendLedger(
                            item.skuId(),
                            InventoryChangeType.SALES_SHIP_OUT,
                            InventoryReferenceType.SALES_ORDER,
                            header.getId(),
                            onHandBefore, -item.quantity(), onHandAfter,
                            reserved, 0, reserved,
                            costSnapshot, costSnapshot, costSnapshot,
                            "蝦皮匯入完成出貨扣庫：" + parsed.platformOrderNo(),
                            operatorId);

                    if (item.returnedQuantity() > 0) {
                        returnLines.add(new PendingReturnLine(
                                itemEntity.getId(),
                                item.skuId(),
                                item.returnedQuantity(),
                                costSnapshot));
                    }
                }

                totalCogs = totalCogs.setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
                BigDecimal grossProfit = inventoryCostCalculator.calculateGrossProfit(toFeeSnapshot(parsed), totalCogs);
                salesOrderMapper.updateHeaderCogsAndProfit(header.getId(), totalCogs, grossProfit);

                // Step 2: if any item has returnedQuantity > 0, auto-create PENDING_INSPECTION sales return (no stock change)
                int returnsCreated = 0;
                if (!returnLines.isEmpty()) {
                    createPendingSalesReturn(header.getId(), parsed.platformOrderNo(), returnLines);
                    returnsCreated = 1;
                }
                yield new ProcessResult(1, 0, 0, returnsCreated);
            }
        };
    }

    private ProcessResult handleExistingOrder(
            SalesOrder existing,
            List<SalesOrderItem> existingItems,
            ParsedOrder parsed,
            Map<Long, SkuInventory> inventoryMap,
            Map<Long, String> skuCodeMap,
            List<StockShortageError> shortages,
            Long operatorId) {
        SalesOrderStatus currentStatus = SalesOrderStatus.valueOf(existing.getStatus());
        SalesOrderStatus targetStatus = parsed.status();

        // Same non-COMPLETED status: no state change -> skip
        if (currentStatus == targetStatus && currentStatus != SalesOrderStatus.COMPLETED) {
            return new ProcessResult(0, 0, 1, 0);
        }

        // COMPLETED -> COMPLETED: only trigger sales return if returned_quantity increased (delta > 0)
        if (currentStatus == SalesOrderStatus.COMPLETED && targetStatus == SalesOrderStatus.COMPLETED) {
            Map<String, ParsedOrderItem> parsedByCode = parsed.items().stream()
                    .collect(Collectors.toMap(ParsedOrderItem::shopeeItemModelCode, i -> i));

            List<PendingReturnLine> returnLines = new ArrayList<>();
            for (SalesOrderItem existingItem : existingItems) {
                ParsedOrderItem parsedItem = parsedByCode.get(existingItem.getShopeeItemModelCode());
                if (parsedItem == null) {
                    continue;
                }
                int oldRetQty = existingItem.getReturnedQuantity() != null ? existingItem.getReturnedQuantity() : 0;
                int newRetQty = parsedItem.returnedQuantity();
                if (newRetQty > existingItem.getQuantity()) {
                    throw new BusinessException(
                            HttpStatus.BAD_REQUEST,
                            "INVALID_RETURN_QUANTITY",
                            String.format("訂單 %s 商品 %s 退貨數量（%d）不可超過原訂購數量（%d）",
                                    parsed.platformOrderNo(), existingItem.getShopeeItemModelCode(),
                                    newRetQty, existingItem.getQuantity()));
                }
                int delta = newRetQty - oldRetQty;
                if (delta > 0) {
                    salesOrderMapper.updateItemReturnedQuantity(existingItem.getId(), newRetQty);
                    BigDecimal origCost = existingItem.getUnitCostSnapshot() != null
                            ? existingItem.getUnitCostSnapshot()
                            : BigDecimal.ZERO.setScale(InventoryCostCalculator.COST_SCALE, InventoryCostCalculator.ROUNDING);
                    returnLines.add(new PendingReturnLine(
                            existingItem.getId(),
                            existingItem.getSkuId(),
                            delta,
                            origCost));
                }
            }

            if (returnLines.isEmpty()) {
                return new ProcessResult(0, 0, 1, 0);
            }
            createPendingSalesReturn(existing.getId(), parsed.platformOrderNo(), returnLines);
            return new ProcessResult(0, 1, 0, 1);
        }

        // TO_SHIP -> SHIPPING: overwrite latest fees, keep reserved unchanged
        if (currentStatus == SalesOrderStatus.TO_SHIP && targetStatus == SalesOrderStatus.SHIPPING) {
            applyHeaderUpdateFields(existing, parsed, null, null);
            salesOrderMapper.updateHeader(existing);
            return new ProcessResult(0, 1, 0, 0);
        }

        // TO_SHIP / SHIPPING -> CANCELLED: release reserved, overwrite latest fees, strictly NO sales return
        if ((currentStatus == SalesOrderStatus.TO_SHIP || currentStatus == SalesOrderStatus.SHIPPING)
                && targetStatus == SalesOrderStatus.CANCELLED) {
            applyHeaderUpdateFields(existing, parsed, null, null);
            salesOrderMapper.updateHeader(existing);

            for (SalesOrderItem existingItem : existingItems) {
                SkuInventory inv = inventoryMap.get(existingItem.getSkuId());
                int onHand = inv.getOnHand();
                int reservedBefore = inv.getReserved();
                int releaseQty = existingItem.getQuantity();
                if (reservedBefore < releaseQty) {
                    throw new BusinessException(
                            HttpStatus.CONFLICT,
                            "INVALID_RESERVED_STATE",
                            String.format("訂單 %s 釋放鎖定庫存異常：SKU %d 目前 reserved=%d < 需釋放=%d",
                                    parsed.platformOrderNo(), existingItem.getSkuId(), reservedBefore, releaseQty));
                }
                int reservedAfter = reservedBefore - releaseQty;
                inv.setReserved(reservedAfter);
                skuInventoryMapper.updateInventory(inv);

                appendLedger(
                        existingItem.getSkuId(),
                        InventoryChangeType.SALES_UNRESERVE,
                        InventoryReferenceType.SALES_ORDER,
                        existing.getId(),
                        onHand, 0, onHand,
                        reservedBefore, -releaseQty, reservedAfter,
                        inv.getAvgUnitCost(), inv.getAvgUnitCost(), inv.getAvgUnitCost(),
                        "蝦皮訂單不成立釋放鎖定庫存：" + parsed.platformOrderNo(),
                        operatorId);
            }
            return new ProcessResult(0, 1, 0, 0);
        }

        // TO_SHIP / SHIPPING -> COMPLETED: check on_hand, release reserved & deduct on_hand, overwrite fees, lock COGS & gross_profit, create return if delta > 0
        if ((currentStatus == SalesOrderStatus.TO_SHIP || currentStatus == SalesOrderStatus.SHIPPING)
                && targetStatus == SalesOrderStatus.COMPLETED) {
            Map<Long, Integer> requiredBySku = new LinkedHashMap<>();
            for (SalesOrderItem existingItem : existingItems) {
                requiredBySku.merge(existingItem.getSkuId(), existingItem.getQuantity(), Integer::sum);
            }
            if (!checkStockSufficiency(parsed.platformOrderNo(), requiredBySku, inventoryMap, skuCodeMap, shortages)) {
                return new ProcessResult(0, 0, 0, 0);
            }

            Map<String, ParsedOrderItem> parsedByCode = parsed.items().stream()
                    .collect(Collectors.toMap(ParsedOrderItem::shopeeItemModelCode, i -> i));

            BigDecimal totalCogs = ZERO_MONEY;
            List<PendingReturnLine> returnLines = new ArrayList<>();

            for (SalesOrderItem existingItem : existingItems) {
                SkuInventory inv = inventoryMap.get(existingItem.getSkuId());
                BigDecimal costSnapshot = inv.getAvgUnitCost().setScale(
                        InventoryCostCalculator.COST_SCALE, InventoryCostCalculator.ROUNDING);
                int qty = existingItem.getQuantity();
                int onHandBefore = inv.getOnHand();
                int onHandAfter = onHandBefore - qty;
                int reservedBefore = inv.getReserved();
                if (reservedBefore < qty) {
                    throw new BusinessException(
                            HttpStatus.CONFLICT,
                            "INVALID_RESERVED_STATE",
                            String.format("訂單 %s 出貨扣減鎖定庫存異常：SKU %d 目前 reserved=%d < 需扣減=%d",
                                    parsed.platformOrderNo(), existingItem.getSkuId(), reservedBefore, qty));
                }
                int reservedAfter = reservedBefore - qty;

                inv.setOnHand(onHandAfter);
                inv.setReserved(reservedAfter);
                skuInventoryMapper.updateInventory(inv);

                ParsedOrderItem parsedItem = parsedByCode.get(existingItem.getShopeeItemModelCode());
                BigDecimal latestUnitPrice = parsedItem != null ? parsedItem.unitPrice() : existingItem.getUnitPrice();
                int oldRetQty = existingItem.getReturnedQuantity() != null ? existingItem.getReturnedQuantity() : 0;
                int newRetQty = parsedItem != null ? parsedItem.returnedQuantity() : oldRetQty;
                if (newRetQty > qty) {
                    throw new BusinessException(
                            HttpStatus.BAD_REQUEST,
                            "INVALID_RETURN_QUANTITY",
                            String.format("訂單 %s 商品 %s 退貨數量（%d）不可超過訂購數量（%d）",
                                    parsed.platformOrderNo(), existingItem.getShopeeItemModelCode(), newRetQty, qty));
                }

                salesOrderMapper.updateItemOnComplete(
                        existingItem.getId(), latestUnitPrice, newRetQty, costSnapshot);

                BigDecimal lineCogs = inventoryCostCalculator.calculateTotalCost(qty, costSnapshot);
                totalCogs = totalCogs.add(lineCogs);

                appendLedger(
                        existingItem.getSkuId(),
                        InventoryChangeType.SALES_SHIP_OUT,
                        InventoryReferenceType.SALES_ORDER,
                        existing.getId(),
                        onHandBefore, -qty, onHandAfter,
                        reservedBefore, -qty, reservedAfter,
                        costSnapshot, costSnapshot, costSnapshot,
                        "蝦皮訂單完成出貨扣庫：" + parsed.platformOrderNo(),
                        operatorId);

                int delta = newRetQty - oldRetQty;
                if (delta > 0) {
                    returnLines.add(new PendingReturnLine(
                            existingItem.getId(),
                            existingItem.getSkuId(),
                            delta,
                            costSnapshot));
                }
            }

            totalCogs = totalCogs.setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
            BigDecimal grossProfit = inventoryCostCalculator.calculateGrossProfit(toFeeSnapshot(parsed), totalCogs);
            applyHeaderUpdateFields(existing, parsed, totalCogs, grossProfit);
            salesOrderMapper.updateHeader(existing);

            int returnsCreated = 0;
            if (!returnLines.isEmpty()) {
                createPendingSalesReturn(existing.getId(), parsed.platformOrderNo(), returnLines);
                returnsCreated = 1;
            }
            return new ProcessResult(0, 1, 0, returnsCreated);
        }

        // Backward or terminal-state overlap from an older Shopee export: skip safely for idempotency
        log.warn("Skipping stale/backward Shopee order transition for {}: {} -> {}",
                parsed.platformOrderNo(), currentStatus, targetStatus);
        return new ProcessResult(0, 0, 1, 0);
    }

    private boolean checkStockSufficiency(
            String platformOrderNo,
            Map<Long, Integer> requiredBySku,
            Map<Long, SkuInventory> inventoryMap,
            Map<Long, String> skuCodeMap,
            List<StockShortageError> shortages) {
        boolean sufficient = true;
        for (Map.Entry<Long, Integer> entry : requiredBySku.entrySet()) {
            Long skuId = entry.getKey();
            int requiredQty = entry.getValue();
            SkuInventory inv = inventoryMap.get(skuId);
            int currentOnHand = inv.getOnHand();
            if (currentOnHand < requiredQty) {
                sufficient = false;
                shortages.add(new StockShortageError(
                        platformOrderNo,
                        skuCodeMap.getOrDefault(skuId, String.valueOf(skuId)),
                        requiredQty,
                        currentOnHand,
                        requiredQty - currentOnHand));
            }
        }
        return sufficient;
    }

    private void createPendingSalesReturn(Long salesOrderId, String platformOrderNo, List<PendingReturnLine> lines) {
        SalesReturn sr = new SalesReturn();
        sr.setReturnNo(documentNumberGenerator.next(DocumentSequenceType.SR));
        sr.setSalesOrderId(salesOrderId);
        sr.setStatus(SalesReturnStatus.PENDING_INSPECTION.name());
        sr.setNote("蝦皮匯入自動建立銷退單：" + platformOrderNo);
        salesReturnMapper.insertHeader(sr);

        for (PendingReturnLine line : lines) {
            SalesReturnItem item = new SalesReturnItem();
            item.setSalesReturnId(sr.getId());
            item.setSalesOrderItemId(line.salesOrderItemId());
            item.setSkuId(line.skuId());
            item.setReturnQty(line.returnQty());
            item.setGoodQty(0);
            item.setDefectiveQty(0);
            item.setDefectiveDisposition(null);
            item.setOriginalUnitCost(line.originalUnitCost());
            salesReturnMapper.insertItem(item);
        }
    }

    private SalesOrder buildHeaderEntity(ParsedOrder parsed, BigDecimal totalCogs, BigDecimal grossProfit) {
        SalesOrder header = new SalesOrder();
        header.setPlatformOrderNo(parsed.platformOrderNo());
        header.setStatus(parsed.status().name());
        header.setOrderCreatedAt(parsed.orderCreatedAt());
        header.setCompletedAt(parsed.completedAt());
        header.setProductTotalAmount(parsed.productTotalAmount());
        header.setBuyerShippingFee(parsed.buyerShippingFee());
        header.setSellerVoucher(parsed.sellerVoucher());
        header.setSellerCoinCashback(parsed.sellerCoinCashback());
        header.setTransactionFee(parsed.transactionFee());
        header.setServiceFee(parsed.serviceFee());
        header.setPaymentProcessingFee(parsed.paymentProcessingFee());
        header.setReturnShippingFee(parsed.returnShippingFee());
        header.setTotalCogs(totalCogs);
        header.setGrossProfit(grossProfit);
        return header;
    }

    private void applyHeaderUpdateFields(
            SalesOrder existing,
            ParsedOrder parsed,
            BigDecimal totalCogs,
            BigDecimal grossProfit) {
        existing.setStatus(parsed.status().name());
        if (parsed.orderCreatedAt() != null) {
            existing.setOrderCreatedAt(parsed.orderCreatedAt());
        }
        existing.setCompletedAt(parsed.completedAt());
        // Overwrite ALL fee fields with latest Excel values on status transition
        existing.setProductTotalAmount(parsed.productTotalAmount());
        existing.setBuyerShippingFee(parsed.buyerShippingFee());
        existing.setSellerVoucher(parsed.sellerVoucher());
        existing.setSellerCoinCashback(parsed.sellerCoinCashback());
        existing.setTransactionFee(parsed.transactionFee());
        existing.setServiceFee(parsed.serviceFee());
        existing.setPaymentProcessingFee(parsed.paymentProcessingFee());
        existing.setReturnShippingFee(parsed.returnShippingFee());
        existing.setTotalCogs(totalCogs);
        existing.setGrossProfit(grossProfit);
    }

    private SalesOrderFeeSnapshot toFeeSnapshot(ParsedOrder parsed) {
        return new SalesOrderFeeSnapshot(
                parsed.productTotalAmount(),
                parsed.buyerShippingFee(),
                parsed.sellerVoucher(),
                parsed.sellerCoinCashback(),
                parsed.transactionFee(),
                parsed.serviceFee(),
                parsed.paymentProcessingFee(),
                parsed.returnShippingFee());
    }

    private void appendLedger(
            Long skuId,
            InventoryChangeType changeType,
            InventoryReferenceType referenceType,
            Long referenceId,
            int onHandBefore,
            int onHandDelta,
            int onHandAfter,
            int reservedBefore,
            int reservedDelta,
            int reservedAfter,
            BigDecimal avgCostBefore,
            BigDecimal transactionUnitCost,
            BigDecimal avgCostAfter,
            String note,
            Long operatorId) {
        InventoryLedger ledger = new InventoryLedger();
        ledger.setSkuId(skuId);
        ledger.setChangeType(changeType.name());
        ledger.setReferenceType(referenceType.name());
        ledger.setReferenceId(referenceId);
        ledger.setOnHandBefore(onHandBefore);
        ledger.setOnHandDelta(onHandDelta);
        ledger.setOnHandAfter(onHandAfter);
        ledger.setReservedBefore(reservedBefore);
        ledger.setReservedDelta(reservedDelta);
        ledger.setReservedAfter(reservedAfter);
        ledger.setAvgUnitCostBefore(avgCostBefore);
        ledger.setTransactionUnitCost(transactionUnitCost);
        ledger.setAvgUnitCostAfter(avgCostAfter);
        ledger.setNote(note);
        ledger.setCreatedBy(operatorId);
        inventoryLedgerMapper.insert(ledger);
    }

    private Map<String, SalesOrder> fetchExistingOrdersForUpdateInChunks(List<String> sortedOrderNos) {
        Map<String, SalesOrder> result = new HashMap<>();
        for (int i = 0; i < sortedOrderNos.size(); i += BATCH_QUERY_CHUNK_SIZE) {
            List<String> chunk = sortedOrderNos.subList(i, Math.min(i + BATCH_QUERY_CHUNK_SIZE, sortedOrderNos.size()));
            for (SalesOrder order : salesOrderMapper.selectByPlatformOrderNosForUpdate(chunk)) {
                result.put(order.getPlatformOrderNo(), order);
            }
        }
        return result;
    }

    private Map<Long, List<SalesOrderItem>> fetchExistingItemsInChunks(Iterable<SalesOrder> existingOrders) {
        List<Long> orderIds = new ArrayList<>();
        for (SalesOrder o : existingOrders) {
            orderIds.add(o.getId());
        }
        Map<Long, List<SalesOrderItem>> result = new HashMap<>();
        for (int i = 0; i < orderIds.size(); i += BATCH_QUERY_CHUNK_SIZE) {
            List<Long> chunk = orderIds.subList(i, Math.min(i + BATCH_QUERY_CHUNK_SIZE, orderIds.size()));
            for (SalesOrderItem item : salesOrderMapper.selectItemsByOrderIds(chunk)) {
                result.computeIfAbsent(item.getSalesOrderId(), k -> new ArrayList<>()).add(item);
            }
        }
        return result;
    }

    private Map<Long, SkuInventory> lockInventoriesInAscendingChunks(List<Long> sortedSkuIds) {
        Map<Long, SkuInventory> result = new LinkedHashMap<>();
        for (int i = 0; i < sortedSkuIds.size(); i += BATCH_QUERY_CHUNK_SIZE) {
            List<Long> chunk = sortedSkuIds.subList(i, Math.min(i + BATCH_QUERY_CHUNK_SIZE, sortedSkuIds.size()));
            for (SkuInventory inv : skuInventoryMapper.selectBySkuIdsOrderBySkuIdAscForUpdate(chunk)) {
                result.put(inv.getSkuId(), inv);
            }
        }
        return result;
    }

    private Map<Long, String> fetchSkuCodesInChunks(List<Long> skuIds) {
        Map<Long, String> result = new HashMap<>();
        for (int i = 0; i < skuIds.size(); i += BATCH_QUERY_CHUNK_SIZE) {
            List<Long> chunk = skuIds.subList(i, Math.min(i + BATCH_QUERY_CHUNK_SIZE, skuIds.size()));
            for (Sku sku : skuMapper.selectByIds(chunk)) {
                result.put(sku.getId(), sku.getInternalSkuCode());
            }
        }
        return result;
    }

    private record PendingReturnLine(
            Long salesOrderItemId,
            Long skuId,
            int returnQty,
            BigDecimal originalUnitCost
    ) {
    }

    private record ProcessResult(
            int created,
            int updated,
            int skipped,
            int salesReturnsCreated
    ) {
    }
}
