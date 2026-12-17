package com.apparel.erp.finance.mapper;

import com.apparel.erp.finance.domain.OperatingExpense;
import com.apparel.erp.finance.domain.OperatingExpenseView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Mapper
public interface OperatingExpenseMapper {

    int insert(OperatingExpense expense);

    Optional<OperatingExpenseView> findViewById(@Param("id") Long id);

    long countByCondition(
            @Param("expenseType") String expenseType,
            @Param("purchaseOrderId") Long purchaseOrderId,
            @Param("keyword") String keyword,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc
    );

    List<OperatingExpenseView> selectPageByCondition(
            @Param("expenseType") String expenseType,
            @Param("purchaseOrderId") Long purchaseOrderId,
            @Param("keyword") String keyword,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc,
            @Param("offset") int offset,
            @Param("size") int size
    );
}
