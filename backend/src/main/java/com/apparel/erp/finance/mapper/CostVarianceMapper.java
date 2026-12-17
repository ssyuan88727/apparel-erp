package com.apparel.erp.finance.mapper;

import com.apparel.erp.finance.domain.CostVariance;
import com.apparel.erp.finance.domain.CostVarianceView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

@Mapper
public interface CostVarianceMapper {

    int insert(CostVariance variance);

    List<CostVariance> selectByReference(
            @Param("referenceType") String referenceType,
            @Param("referenceId") Long referenceId
    );

    long countByCondition(
            @Param("varianceType") String varianceType,
            @Param("referenceType") String referenceType,
            @Param("referenceId") Long referenceId,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc
    );

    List<CostVarianceView> selectPageByCondition(
            @Param("varianceType") String varianceType,
            @Param("referenceType") String referenceType,
            @Param("referenceId") Long referenceId,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc,
            @Param("offset") int offset,
            @Param("size") int size
    );
}
