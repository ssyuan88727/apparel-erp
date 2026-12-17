package com.apparel.erp.inventory.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record InventoryLedgerItem(
        Long id,
        Long skuId,
        String changeType,
        String referenceType,
        Long referenceId,
        Integer onHandBefore,
        Integer onHandDelta,
        Integer onHandAfter,
        Integer reservedBefore,
        Integer reservedDelta,
        Integer reservedAfter,
        BigDecimal avgUnitCostBefore,
        BigDecimal transactionUnitCost,
        BigDecimal avgUnitCostAfter,
        String note,
        Long createdBy,
        String createdByName,
        Instant createdAt
) {
}
