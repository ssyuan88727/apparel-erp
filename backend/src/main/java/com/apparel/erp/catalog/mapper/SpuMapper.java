package com.apparel.erp.catalog.mapper;

import com.apparel.erp.catalog.domain.Spu;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface SpuMapper {

    Optional<Spu> findById(@Param("id") Long id);

    Optional<Spu> findBySpuCode(@Param("spuCode") String spuCode);

    long countByCondition(@Param("keyword") String keyword, @Param("isActive") Boolean isActive);

    List<Spu> selectPageByCondition(
            @Param("keyword") String keyword,
            @Param("isActive") Boolean isActive,
            @Param("offset") int offset,
            @Param("size") int size
    );

    int insert(Spu spu);

    int update(Spu spu);
}
