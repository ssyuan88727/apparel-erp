package com.apparel.erp.catalog.service;

import com.apparel.erp.catalog.domain.ShopeeSkuMapping;
import com.apparel.erp.catalog.domain.ShopeeSkuMappingView;
import com.apparel.erp.catalog.domain.SupplierSkuMapping;
import com.apparel.erp.catalog.domain.SupplierSkuMappingView;
import com.apparel.erp.catalog.dto.CreateShopeeSkuMappingRequest;
import com.apparel.erp.catalog.dto.CreateSupplierSkuMappingRequest;
import com.apparel.erp.catalog.dto.PatchShopeeSkuMappingRequest;
import com.apparel.erp.catalog.dto.PatchSupplierSkuMappingRequest;
import com.apparel.erp.catalog.dto.ShopeeSkuMappingResponse;
import com.apparel.erp.catalog.dto.SupplierSkuMappingResponse;
import com.apparel.erp.catalog.mapper.ShopeeSkuMappingMapper;
import com.apparel.erp.catalog.mapper.SkuMapper;
import com.apparel.erp.catalog.mapper.SupplierMapper;
import com.apparel.erp.catalog.mapper.SupplierSkuMappingMapper;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.inventory.domain.InventoryCostCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MappingService {

    private final SupplierMapper supplierMapper;
    private final SkuMapper skuMapper;
    private final SupplierSkuMappingMapper supplierSkuMappingMapper;
    private final ShopeeSkuMappingMapper shopeeSkuMappingMapper;

    public PageResponse<SupplierSkuMappingResponse> listSupplierSkuMappings(
            Long supplierId, Long skuId, String keyword, Boolean isActive, Integer page, Integer size) {
        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);
        String trimmedKeyword = trimToNull(keyword);

        long total = supplierSkuMappingMapper.countByCondition(supplierId, skuId, trimmedKeyword, isActive);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<SupplierSkuMappingResponse> items = supplierSkuMappingMapper
                .selectPageByCondition(supplierId, skuId, trimmedKeyword, isActive, offset, normalizedSize)
                .stream()
                .map(this::toSupplierMappingResponse)
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    @Transactional(rollbackFor = Exception.class)
    public SupplierSkuMappingResponse createSupplierSkuMapping(CreateSupplierSkuMappingRequest request) {
        if (supplierMapper.findById(request.supplierId()).isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "SUPPLIER_NOT_FOUND",
                    "找不到指定的廠商：" + request.supplierId());
        }
        if (skuMapper.findById(request.skuId()).isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND",
                    "找不到指定的 SKU：" + request.skuId());
        }

        String supplierSkuCode = request.supplierSkuCode().trim();
        if (supplierSkuMappingMapper.existsByUniqueKey(request.supplierId(), request.skuId(), supplierSkuCode)) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SUPPLIER_SKU_MAPPING",
                    "同一廠商下已存在相同的 SKU 與廠商貨號映射：" + supplierSkuCode);
        }

        SupplierSkuMapping mapping = new SupplierSkuMapping();
        mapping.setSupplierId(request.supplierId());
        mapping.setSkuId(request.skuId());
        mapping.setSupplierSkuCode(supplierSkuCode);
        mapping.setReferencePurchasePrice(scaleMoney(request.referencePurchasePrice()));
        mapping.setIsActive(true);
        supplierSkuMappingMapper.insert(mapping);

        SupplierSkuMappingView saved = supplierSkuMappingMapper.findViewById(mapping.getId()).orElseThrow();
        return toSupplierMappingResponse(saved);
    }

    @Transactional(rollbackFor = Exception.class)
    public SupplierSkuMappingResponse patchSupplierSkuMapping(Long mappingId, PatchSupplierSkuMappingRequest request) {
        SupplierSkuMapping existing = supplierSkuMappingMapper.findById(mappingId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SUPPLIER_SKU_MAPPING_NOT_FOUND",
                        "找不到指定的廠商貨號映射：" + mappingId));

        if (request.referencePurchasePrice() != null) {
            existing.setReferencePurchasePrice(scaleMoney(request.referencePurchasePrice()));
        }
        if (request.isActive() != null) {
            existing.setIsActive(request.isActive());
        }
        supplierSkuMappingMapper.update(existing);

        SupplierSkuMappingView updated = supplierSkuMappingMapper.findViewById(mappingId).orElseThrow();
        return toSupplierMappingResponse(updated);
    }

    public PageResponse<ShopeeSkuMappingResponse> listShopeeSkuMappings(
            Long skuId, String keyword, Boolean isActive, Integer page, Integer size) {
        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);
        String trimmedKeyword = trimToNull(keyword);

        long total = shopeeSkuMappingMapper.countByCondition(skuId, trimmedKeyword, isActive);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<ShopeeSkuMappingResponse> items = shopeeSkuMappingMapper
                .selectPageByCondition(skuId, trimmedKeyword, isActive, offset, normalizedSize)
                .stream()
                .map(this::toShopeeMappingResponse)
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    @Transactional(rollbackFor = Exception.class)
    public ShopeeSkuMappingResponse createShopeeSkuMapping(CreateShopeeSkuMappingRequest request) {
        if (skuMapper.findById(request.skuId()).isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND",
                    "找不到指定的 SKU：" + request.skuId());
        }

        String shopeeCode = request.shopeeItemModelCode().trim();
        if (shopeeSkuMappingMapper.findByShopeeItemModelCode(shopeeCode).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SHOPEE_SKU_MAPPING",
                    "蝦皮商品編碼已存在映射：" + shopeeCode);
        }

        ShopeeSkuMapping mapping = new ShopeeSkuMapping();
        mapping.setShopeeItemModelCode(shopeeCode);
        mapping.setShopeeItemName(trimToNull(request.shopeeItemName()));
        mapping.setShopeeModelName(trimToNull(request.shopeeModelName()));
        mapping.setSkuId(request.skuId());
        mapping.setIsActive(true);
        shopeeSkuMappingMapper.insert(mapping);

        ShopeeSkuMappingView saved = shopeeSkuMappingMapper.findViewById(mapping.getId()).orElseThrow();
        return toShopeeMappingResponse(saved);
    }

    @Transactional(rollbackFor = Exception.class)
    public ShopeeSkuMappingResponse patchShopeeSkuMapping(Long mappingId, PatchShopeeSkuMappingRequest request) {
        ShopeeSkuMapping existing = shopeeSkuMappingMapper.findById(mappingId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SHOPEE_SKU_MAPPING_NOT_FOUND",
                        "找不到指定的蝦皮商品映射：" + mappingId));

        if (request.skuId() != null) {
            if (skuMapper.findById(request.skuId()).isEmpty()) {
                throw new BusinessException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND",
                        "找不到指定的 SKU：" + request.skuId());
            }
            existing.setSkuId(request.skuId());
        }
        if (request.shopeeItemName() != null) {
            existing.setShopeeItemName(trimToNull(request.shopeeItemName()));
        }
        if (request.shopeeModelName() != null) {
            existing.setShopeeModelName(trimToNull(request.shopeeModelName()));
        }
        if (request.isActive() != null) {
            existing.setIsActive(request.isActive());
        }
        shopeeSkuMappingMapper.update(existing);

        ShopeeSkuMappingView updated = shopeeSkuMappingMapper.findViewById(mappingId).orElseThrow();
        return toShopeeMappingResponse(updated);
    }

    private BigDecimal scaleMoney(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private SupplierSkuMappingResponse toSupplierMappingResponse(SupplierSkuMappingView v) {
        return new SupplierSkuMappingResponse(
                v.getId(),
                v.getSupplierId(),
                v.getSupplierCode(),
                v.getSupplierName(),
                v.getSkuId(),
                v.getInternalSkuCode(),
                v.getSpuName(),
                v.getColor(),
                v.getSize(),
                v.getSupplierSkuCode(),
                v.getReferencePurchasePrice(),
                v.getIsActive(),
                v.getCreatedAt(),
                v.getUpdatedAt()
        );
    }

    private ShopeeSkuMappingResponse toShopeeMappingResponse(ShopeeSkuMappingView v) {
        return new ShopeeSkuMappingResponse(
                v.getId(),
                v.getShopeeItemModelCode(),
                v.getShopeeItemName(),
                v.getShopeeModelName(),
                v.getSkuId(),
                v.getInternalSkuCode(),
                v.getSpuName(),
                v.getColor(),
                v.getSize(),
                v.getIsActive(),
                v.getCreatedAt(),
                v.getUpdatedAt()
        );
    }
}
