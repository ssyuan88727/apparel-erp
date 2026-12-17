package com.apparel.erp.inventory.mapper;

import com.apparel.erp.inventory.domain.InventoryAdjustment;
import com.apparel.erp.inventory.domain.InventoryAdjustmentItem;
import com.apparel.erp.inventory.domain.InventoryAdjustmentItemView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Mapper
public interface InventoryAdjustmentMapper {

    int insertHeader(InventoryAdjustment adjustment);

    int insertItem(InventoryAdjustmentItem item);

    Optional<InventoryAdjustment> findById(@Param("id") Long id);

    long countByCondition(
            @Param("reasonType") String reasonType,
            @Param("keyword") String keyword,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc
    );

    List<InventoryAdjustment> selectPageByCondition(
            @Param("reasonType") String reasonType,
            @Param("keyword") String keyword,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc,
            @Param("offset") int offset,
            @Param("size") int size
    );

    List<InventoryAdjustmentItemView> selectItemsByAdjustmentIds(@Param("adjustmentIds") List<Long> adjustmentIds);
}
