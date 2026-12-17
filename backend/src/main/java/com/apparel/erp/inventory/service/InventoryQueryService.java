package com.apparel.erp.inventory.service;

import com.apparel.erp.catalog.mapper.SkuMapper;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.inventory.domain.InventoryLedgerView;
import com.apparel.erp.inventory.domain.InventoryOverviewRow;
import com.apparel.erp.inventory.dto.InventoryLedgerItem;
import com.apparel.erp.inventory.dto.InventoryOverviewItem;
import com.apparel.erp.inventory.mapper.InventoryLedgerMapper;
import com.apparel.erp.inventory.mapper.SkuInventoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class InventoryQueryService {

    private final SkuInventoryMapper skuInventoryMapper;
    private final InventoryLedgerMapper inventoryLedgerMapper;
    private final SkuMapper skuMapper;

    public PageResponse<InventoryOverviewItem> listInventories(
            String keyword, Boolean shortageOnly, Boolean isActive, Integer page, Integer size) {
        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);
        String trimmedKeyword = trimToNull(keyword);

        long total = skuInventoryMapper.countOverviewByCondition(trimmedKeyword, shortageOnly, isActive);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<InventoryOverviewItem> items = skuInventoryMapper
                .selectOverviewPageByCondition(trimmedKeyword, shortageOnly, isActive, offset, normalizedSize)
                .stream()
                .map(this::toOverviewItem)
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    public PageResponse<InventoryLedgerItem> listSkuLedger(Long skuId, Integer page, Integer size) {
        if (skuMapper.findById(skuId).isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND",
                    "找不到指定的 SKU：" + skuId);
        }

        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);

        long total = inventoryLedgerMapper.countBySkuId(skuId);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<InventoryLedgerItem> items = inventoryLedgerMapper
                .selectPageBySkuId(skuId, offset, normalizedSize)
                .stream()
                .map(this::toLedgerItem)
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private InventoryOverviewItem toOverviewItem(InventoryOverviewRow row) {
        return new InventoryOverviewItem(
                row.getSkuId(),
                row.getSpuId(),
                row.getSpuCode(),
                row.getSpuName(),
                row.getInternalSkuCode(),
                row.getColor(),
                row.getSize(),
                row.getImageUrl(),
                row.getSkuActive(),
                row.getOnHand(),
                row.getReserved(),
                row.getAvailable(),
                row.getAvgUnitCost(),
                row.getUpdatedAt()
        );
    }

    private InventoryLedgerItem toLedgerItem(InventoryLedgerView v) {
        return new InventoryLedgerItem(
                v.getId(),
                v.getSkuId(),
                v.getChangeType(),
                v.getReferenceType(),
                v.getReferenceId(),
                v.getOnHandBefore(),
                v.getOnHandDelta(),
                v.getOnHandAfter(),
                v.getReservedBefore(),
                v.getReservedDelta(),
                v.getReservedAfter(),
                v.getAvgUnitCostBefore(),
                v.getTransactionUnitCost(),
                v.getAvgUnitCostAfter(),
                v.getNote(),
                v.getCreatedBy(),
                v.getCreatedByName(),
                v.getCreatedAt()
        );
    }
}
