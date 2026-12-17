package com.apparel.erp.sales.mapper;

import com.apparel.erp.sales.domain.ExcelColumnMapping;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface ExcelColumnMappingMapper {

    List<ExcelColumnMapping> selectAll();

    Optional<ExcelColumnMapping> findBySystemFieldKey(@Param("systemFieldKey") String systemFieldKey);

    int insert(ExcelColumnMapping mapping);

    int updateBySystemFieldKey(ExcelColumnMapping mapping);
}
