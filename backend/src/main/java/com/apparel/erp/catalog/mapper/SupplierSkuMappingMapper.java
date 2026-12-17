package com.apparel.erp.catalog.mapper;

import com.apparel.erp.catalog.domain.SupplierSkuMapping;
import com.apparel.erp.catalog.domain.SupplierSkuMappingView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface SupplierSkuMappingMapper {

    Optional<SupplierSkuMapping> findById(@Param("id") Long id);

    Optional<SupplierSkuMappingView> findViewById(@Param("id") Long id);

    boolean existsByUniqueKey(
            @Param("supplierId") Long supplierId,
            @Param("skuId") Long skuId,
            @Param("supplierSkuCode") String supplierSkuCode
    );

    long countByCondition(
            @Param("supplierId") Long supplierId,
            @Param("skuId") Long skuId,
            @Param("keyword") String keyword,
            @Param("isActive") Boolean isActive
    );

    List<SupplierSkuMappingView> selectPageByCondition(
            @Param("supplierId") Long supplierId,
            @Param("skuId") Long skuId,
            @Param("keyword") String keyword,
            @Param("isActive") Boolean isActive,
            @Param("offset") int offset,
            @Param("size") int size
    );

    int insert(SupplierSkuMapping mapping);

    int update(SupplierSkuMapping mapping);
}
