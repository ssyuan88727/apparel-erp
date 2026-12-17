package com.apparel.erp.sales.mapper;

import com.apparel.erp.sales.domain.SalesOrder;
import com.apparel.erp.sales.domain.SalesOrderItem;
import com.apparel.erp.sales.domain.SalesOrderItemView;
import com.apparel.erp.sales.domain.SalesOrderSummaryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Mapper
public interface SalesOrderMapper {

    Optional<SalesOrder> findById(@Param("id") Long id);

    Optional<SalesOrderSummaryRow> findSummaryById(@Param("id") Long id);

    /**
     * Layer 2 pessimistic lock on existing sales_orders in ascending platform_order_no order
     * before locking sku_inventories in Phase 2 batch import.
     */
    List<SalesOrder> selectByPlatformOrderNosForUpdate(@Param("platformOrderNos") List<String> platformOrderNos);

    List<SalesOrderItem> selectItemsByOrderIds(@Param("orderIds") List<Long> orderIds);

    List<SalesOrderItemView> selectItemViewsByOrderId(@Param("orderId") Long orderId);

    long countByCondition(
            @Param("status") String status,
            @Param("platformOrderNo") String platformOrderNo,
            @Param("completedStartUtc") Instant completedStartUtc,
            @Param("completedEndUtc") Instant completedEndUtc
    );

    List<SalesOrderSummaryRow> selectPageByCondition(
            @Param("status") String status,
            @Param("platformOrderNo") String platformOrderNo,
            @Param("completedStartUtc") Instant completedStartUtc,
            @Param("completedEndUtc") Instant completedEndUtc,
            @Param("offset") int offset,
            @Param("size") int size
    );

    int insertHeader(SalesOrder order);

    int updateHeader(SalesOrder order);

    int updateHeaderCogsAndProfit(
            @Param("id") Long id,
            @Param("totalCogs") BigDecimal totalCogs,
            @Param("grossProfit") BigDecimal grossProfit
    );

    int insertItem(SalesOrderItem item);

    int updateItemOnComplete(
            @Param("id") Long id,
            @Param("unitPrice") BigDecimal unitPrice,
            @Param("returnedQuantity") Integer returnedQuantity,
            @Param("unitCostSnapshot") BigDecimal unitCostSnapshot
    );

    int updateItemReturnedQuantity(
            @Param("id") Long id,
            @Param("returnedQuantity") Integer returnedQuantity
    );
}
