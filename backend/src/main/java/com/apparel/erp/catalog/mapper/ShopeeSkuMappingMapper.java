package com.apparel.erp.catalog.mapper;

import com.apparel.erp.catalog.domain.ShopeeSkuMapping;
import com.apparel.erp.catalog.domain.ShopeeSkuMappingView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface ShopeeSkuMappingMapper {

    Optional<ShopeeSkuMapping> findById(@Param("id") Long id);

    Optional<ShopeeSkuMappingView> findViewById(@Param("id") Long id);

    Optional<ShopeeSkuMapping> findByShopeeItemModelCode(@Param("shopeeItemModelCode") String shopeeItemModelCode);

    List<ShopeeSkuMapping> selectActiveByCodes(@Param("codes") List<String> codes);

    long countByCondition(
            @Param("skuId") Long skuId,
            @Param("keyword") String keyword,
            @Param("isActive") Boolean isActive
    );

    List<ShopeeSkuMappingView> selectPageByCondition(
            @Param("skuId") Long skuId,
            @Param("keyword") String keyword,
            @Param("isActive") Boolean isActive,
            @Param("offset") int offset,
            @Param("size") int size
    );

    int insert(ShopeeSkuMapping mapping);

    int update(ShopeeSkuMapping mapping);
}
