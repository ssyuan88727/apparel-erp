package com.apparel.erp.sales.mapper;

import com.apparel.erp.sales.domain.SalesReturn;
import com.apparel.erp.sales.domain.SalesReturnItem;
import com.apparel.erp.sales.domain.SalesReturnItemView;
import com.apparel.erp.sales.domain.SalesReturnSummaryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Mapper
public interface SalesReturnMapper {

    /**
     * Layer 2 pessimistic lock on sales_returns before checking status or inspecting.
     */
    Optional<SalesReturn> selectByIdForUpdate(@Param("id") Long id);

    Optional<SalesReturnSummaryRow> findSummaryById(@Param("id") Long id);

    List<SalesReturnSummaryRow> selectSummariesBySalesOrderId(@Param("salesOrderId") Long salesOrderId);

    List<SalesReturnItem> selectItemsByReturnId(@Param("salesReturnId") Long salesReturnId);

    List<SalesReturnItemView> selectItemViewsByReturnIds(@Param("returnIds") List<Long> returnIds);

    long countByCondition(
            @Param("status") String status,
            @Param("keyword") String keyword,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc
    );

    List<SalesReturnSummaryRow> selectPageByCondition(
            @Param("status") String status,
            @Param("keyword") String keyword,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc,
            @Param("offset") int offset,
            @Param("size") int size
    );

    int insertHeader(SalesReturn salesReturn);

    int insertItem(SalesReturnItem item);

    int updateItemInspection(
            @Param("id") Long id,
            @Param("goodQty") Integer goodQty,
            @Param("defectiveQty") Integer defectiveQty,
            @Param("defectiveDisposition") String defectiveDisposition
    );

    int markCompleted(
            @Param("id") Long id,
            @Param("inspectedAt") Instant inspectedAt,
            @Param("inspectedBy") Long inspectedBy,
            @Param("note") String note
    );
}
