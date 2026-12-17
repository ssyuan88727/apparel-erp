package com.apparel.erp.purchasing.mapper;

import com.apparel.erp.purchasing.domain.PurchaseOrder;
import com.apparel.erp.purchasing.domain.PurchaseOrderItem;
import com.apparel.erp.purchasing.domain.PurchaseOrderItemView;
import com.apparel.erp.purchasing.domain.PurchaseOrderSummaryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Mapper
public interface PurchaseOrderMapper {

    int insertHeader(PurchaseOrder purchaseOrder);

    int insertItem(PurchaseOrderItem item);

    Optional<PurchaseOrder> findById(@Param("id") Long id);

    /**
     * Pessimistic row lock on purchase_orders (Layer 2 of the 3-layer deadlock-free lock order).
     */
    Optional<PurchaseOrder> selectByIdForUpdate(@Param("id") Long id);

    Optional<PurchaseOrderSummaryRow> findSummaryById(@Param("id") Long id);

    int markVoided(
            @Param("id") Long id,
            @Param("voidedAt") Instant voidedAt,
            @Param("voidReason") String voidReason
    );

    List<PurchaseOrderItemView> selectItemsByPurchaseOrderId(@Param("purchaseOrderId") Long purchaseOrderId);

    long countByCondition(
            @Param("supplierId") Long supplierId,
            @Param("status") String status,
            @Param("keyword") String keyword,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc
    );

    List<PurchaseOrderSummaryRow> selectPageByCondition(
            @Param("supplierId") Long supplierId,
            @Param("status") String status,
            @Param("keyword") String keyword,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc,
            @Param("offset") int offset,
            @Param("size") int size
    );
}
