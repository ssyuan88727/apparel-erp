package com.apparel.erp.catalog.mapper;

import com.apparel.erp.catalog.domain.Sku;
import com.apparel.erp.catalog.domain.SkuLookupRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface SkuMapper {

    Optional<Sku> findById(@Param("id") Long id);

    Optional<Sku> findByInternalSkuCode(@Param("internalSkuCode") String internalSkuCode);

    List<Sku> selectBySpuIds(@Param("spuIds") List<Long> spuIds);

    List<Sku> selectByIds(@Param("ids") List<Long> ids);

    List<Sku> selectByInternalSkuCodes(@Param("codes") List<String> codes);

    List<Sku> selectBySpuId(@Param("spuId") Long spuId);

    int insert(Sku sku);

    int updateStatus(@Param("id") Long id, @Param("isActive") Boolean isActive);

    int updateImageUrl(@Param("id") Long id, @Param("imageUrl") String imageUrl);

    List<SkuLookupRow> lookupSkus(
            @Param("q") String q,
            @Param("supplierId") Long supplierId,
            @Param("limit") int limit
    );
}
