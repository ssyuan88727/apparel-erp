package com.apparel.erp.inventory.mapper;

import com.apparel.erp.inventory.domain.InventoryOverviewRow;
import com.apparel.erp.inventory.domain.SkuInventory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface SkuInventoryMapper {

    int insertInitial(@Param("skuId") Long skuId);

    Optional<SkuInventory> findBySkuId(@Param("skuId") Long skuId);

    /**
     * Locks sku_inventories rows in ascending sku_id order with SQL Server UPDLOCK, ROWLOCK.
     * Caller MUST deduplicate and sort skuIds ascending, and skuIds must not be empty.
     */
    List<SkuInventory> selectBySkuIdsOrderBySkuIdAscForUpdate(@Param("skuIds") List<Long> skuIds);

    int updateInventory(SkuInventory inventory);

    long countOverviewByCondition(
            @Param("keyword") String keyword,
            @Param("shortageOnly") Boolean shortageOnly,
            @Param("isActive") Boolean isActive
    );

    List<InventoryOverviewRow> selectOverviewPageByCondition(
            @Param("keyword") String keyword,
            @Param("shortageOnly") Boolean shortageOnly,
            @Param("isActive") Boolean isActive,
            @Param("offset") int offset,
            @Param("size") int size
    );
}
