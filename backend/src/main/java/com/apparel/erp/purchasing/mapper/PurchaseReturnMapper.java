package com.apparel.erp.purchasing.mapper;

import com.apparel.erp.purchasing.domain.PurchaseReturn;
import com.apparel.erp.purchasing.domain.PurchaseReturnItem;
import com.apparel.erp.purchasing.domain.PurchaseReturnItemView;
import com.apparel.erp.purchasing.domain.PurchaseReturnView;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Mapper
public interface PurchaseReturnMapper {

    int insertHeader(PurchaseReturn purchaseReturn);

    int insertItem(PurchaseReturnItem item);

    Optional<PurchaseReturnView> findViewById(@Param("id") Long id);

    long countByCondition(
            @Param("supplierId") Long supplierId,
            @Param("keyword") String keyword,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc
    );

    List<PurchaseReturnView> selectPageByCondition(
            @Param("supplierId") Long supplierId,
            @Param("keyword") String keyword,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc,
            @Param("offset") int offset,
            @Param("size") int size
    );

    List<PurchaseReturnItemView> selectItemsByReturnIds(@Param("returnIds") List<Long> returnIds);
}
