package com.apparel.erp.catalog.mapper;

import com.apparel.erp.catalog.domain.Supplier;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface SupplierMapper {

    Optional<Supplier> findById(@Param("id") Long id);

    /**
     * Pessimistic row lock on suppliers (Layer 1 of the 3-layer deadlock-free lock order).
     */
    Optional<Supplier> selectByIdForUpdate(@Param("supplierId") Long supplierId);

    Optional<Supplier> findBySupplierCode(@Param("supplierCode") String supplierCode);

    long countByCondition(@Param("keyword") String keyword, @Param("isActive") Boolean isActive);

    List<Supplier> selectPageByCondition(
            @Param("keyword") String keyword,
            @Param("isActive") Boolean isActive,
            @Param("offset") int offset,
            @Param("size") int size
    );

    int insert(Supplier supplier);

    int update(Supplier supplier);
}
