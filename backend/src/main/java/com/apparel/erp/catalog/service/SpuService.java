package com.apparel.erp.catalog.service;

import com.apparel.erp.catalog.domain.Sku;
import com.apparel.erp.catalog.domain.SkuLookupRow;
import com.apparel.erp.catalog.domain.Spu;
import com.apparel.erp.catalog.dto.AddSkusToSpuRequest;
import com.apparel.erp.catalog.dto.CreateSkuItemRequest;
import com.apparel.erp.catalog.dto.SkuLookupItem;
import com.apparel.erp.catalog.dto.SkuResponse;
import com.apparel.erp.catalog.dto.SpuBatchMatrixRequest;
import com.apparel.erp.catalog.dto.SpuResponse;
import com.apparel.erp.catalog.dto.UpdateSkuImageRequest;
import com.apparel.erp.catalog.dto.UpdateSpuRequest;
import com.apparel.erp.catalog.dto.UpdateStatusRequest;
import com.apparel.erp.catalog.mapper.SkuMapper;
import com.apparel.erp.catalog.mapper.SpuMapper;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.inventory.domain.InventoryCostCalculator;
import com.apparel.erp.inventory.mapper.SkuInventoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SpuService {

    private final SpuMapper spuMapper;
    private final SkuMapper skuMapper;
    private final SkuInventoryMapper skuInventoryMapper;

    public PageResponse<SpuResponse> listSpus(String keyword, Boolean isActive, Integer page, Integer size) {
        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);
        String trimmedKeyword = trimToNull(keyword);

        long total = spuMapper.countByCondition(trimmedKeyword, isActive);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<Spu> spus = spuMapper.selectPageByCondition(trimmedKeyword, isActive, offset, normalizedSize);
        List<Long> spuIds = spus.stream().map(Spu::getId).toList();
        Map<Long, List<SkuResponse>> skusBySpuId = spuIds.isEmpty()
                ? Collections.emptyMap()
                : skuMapper.selectBySpuIds(spuIds).stream()
                .collect(Collectors.groupingBy(
                        Sku::getSpuId,
                        Collectors.mapping(this::toSkuResponse, Collectors.toList())
                ));

        List<SpuResponse> items = spus.stream()
                .map(spu -> toSpuResponse(spu, skusBySpuId.getOrDefault(spu.getId(), Collections.emptyList())))
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    @Transactional(rollbackFor = Exception.class)
    public SpuResponse createSpuBatchMatrix(SpuBatchMatrixRequest request) {
        String spuCode = request.spuCode().trim();
        if (spuMapper.findBySpuCode(spuCode).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SPU_CODE",
                    "SPU 款號已存在：" + spuCode);
        }

        validateSkuItemsUniqueInRequest(request.skus());
        List<String> requestedCodes = request.skus().stream()
                .map(item -> item.internalSkuCode().trim())
                .toList();
        checkNoExistingSkuCodes(requestedCodes);

        Spu spu = new Spu();
        spu.setSpuCode(spuCode);
        spu.setName(request.name().trim());
        spu.setCategory(trimToNull(request.category()));
        spu.setDescription(trimToNull(request.description()));
        spu.setImageUrl(normalizeAndValidateImageUrl(request.imageUrl()));
        spu.setIsActive(true);
        spuMapper.insert(spu);

        for (CreateSkuItemRequest item : request.skus()) {
            Sku sku = buildSku(spu.getId(), item);
            skuMapper.insert(sku);
            skuInventoryMapper.insertInitial(sku.getId());
        }

        Spu savedSpu = spuMapper.findById(spu.getId()).orElseThrow();
        List<SkuResponse> savedSkus = skuMapper.selectBySpuId(spu.getId()).stream()
                .map(this::toSkuResponse)
                .toList();
        return toSpuResponse(savedSpu, savedSkus);
    }

    @Transactional(rollbackFor = Exception.class)
    public SpuResponse updateSpu(Long spuId, UpdateSpuRequest request) {
        Spu existing = spuMapper.findById(spuId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SPU_NOT_FOUND",
                        "找不到指定的 SPU：" + spuId));

        existing.setName(request.name().trim());
        existing.setCategory(trimToNull(request.category()));
        existing.setDescription(trimToNull(request.description()));
        existing.setImageUrl(normalizeAndValidateImageUrl(request.imageUrl()));
        existing.setIsActive(request.isActive());
        spuMapper.update(existing);

        Spu updated = spuMapper.findById(spuId).orElseThrow();
        List<SkuResponse> skus = skuMapper.selectBySpuId(spuId).stream()
                .map(this::toSkuResponse)
                .toList();
        return toSpuResponse(updated, skus);
    }

    @Transactional(rollbackFor = Exception.class)
    public List<SkuResponse> addSkusToSpu(Long spuId, AddSkusToSpuRequest request) {
        if (spuMapper.findById(spuId).isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "SPU_NOT_FOUND",
                    "找不到指定的 SPU：" + spuId);
        }

        validateSkuItemsUniqueInRequest(request.skus());

        List<String> requestedCodes = request.skus().stream()
                .map(item -> item.internalSkuCode().trim())
                .toList();
        checkNoExistingSkuCodes(requestedCodes);

        Set<String> existingVariants = skuMapper.selectBySpuId(spuId).stream()
                .map(sku -> variantKey(sku.getColor(), sku.getSize()))
                .collect(Collectors.toSet());
        for (CreateSkuItemRequest item : request.skus()) {
            String key = variantKey(item.color().trim(), item.size().trim());
            if (existingVariants.contains(key)) {
                throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SKU_VARIANT",
                        "該 SPU 下已存在相同顏色與尺碼組合：" + item.color().trim() + " / " + item.size().trim());
            }
        }

        List<Long> createdIds = new ArrayList<>();
        for (CreateSkuItemRequest item : request.skus()) {
            Sku sku = buildSku(spuId, item);
            skuMapper.insert(sku);
            skuInventoryMapper.insertInitial(sku.getId());
            createdIds.add(sku.getId());
        }

        return createdIds.stream()
                .map(id -> skuMapper.findById(id).orElseThrow())
                .map(this::toSkuResponse)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public SkuResponse updateSkuStatus(Long skuId, UpdateStatusRequest request) {
        if (skuMapper.findById(skuId).isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND",
                    "找不到指定的 SKU：" + skuId);
        }
        skuMapper.updateStatus(skuId, request.isActive());
        Sku updated = skuMapper.findById(skuId).orElseThrow();
        return toSkuResponse(updated);
    }

    @Transactional(rollbackFor = Exception.class)
    public SkuResponse updateSkuImage(Long skuId, UpdateSkuImageRequest request) {
        String normalizedImageUrl = normalizeAndValidateImageUrl(request.imageUrl());
        if (skuMapper.findById(skuId).isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND",
                    "找不到指定的 SKU：" + skuId);
        }
        skuMapper.updateImageUrl(skuId, normalizedImageUrl);
        Sku updated = skuMapper.findById(skuId).orElseThrow();
        return toSkuResponse(updated);
    }

    public List<SkuLookupItem> lookupSkus(String q, Long supplierId, Integer limit) {
        int normalizedLimit = PageResponse.normalizeSize(limit);
        String trimmedQ = trimToNull(q);
        List<SkuLookupRow> rows = skuMapper.lookupSkus(trimmedQ, supplierId, normalizedLimit);
        return rows.stream().map(this::toSkuLookupItem).toList();
    }

    private void validateSkuItemsUniqueInRequest(List<CreateSkuItemRequest> items) {
        Set<String> seenCodes = new HashSet<>();
        Set<String> seenVariants = new HashSet<>();
        for (CreateSkuItemRequest item : items) {
            String codeKey = item.internalSkuCode().trim().toUpperCase(Locale.ROOT);
            if (!seenCodes.add(codeKey)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "DUPLICATE_SKU_IN_REQUEST",
                        "請求中包含重複的內部 SKU 編碼：" + item.internalSkuCode().trim());
            }
            String variantKey = variantKey(item.color().trim(), item.size().trim());
            if (!seenVariants.add(variantKey)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "DUPLICATE_SKU_IN_REQUEST",
                        "請求中包含重複的顏色與尺碼組合：" + item.color().trim() + " / " + item.size().trim());
            }
        }
    }

    private void checkNoExistingSkuCodes(List<String> requestedCodes) {
        List<Sku> existing = skuMapper.selectByInternalSkuCodes(requestedCodes);
        if (!existing.isEmpty()) {
            List<String> duplicateCodes = existing.stream().map(Sku::getInternalSkuCode).toList();
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SKU_CODE",
                    "內部 SKU 編碼已存在：" + String.join(", ", duplicateCodes), duplicateCodes);
        }
    }

    private Sku buildSku(Long spuId, CreateSkuItemRequest item) {
        Sku sku = new Sku();
        sku.setSpuId(spuId);
        sku.setInternalSkuCode(item.internalSkuCode().trim());
        sku.setColor(item.color().trim());
        sku.setSize(item.size().trim());
        sku.setDefaultRetailPrice(scaleMoney(item.defaultRetailPrice()));
        sku.setImageUrl(normalizeAndValidateImageUrl(item.imageUrl()));
        sku.setIsActive(true);
        return sku;
    }

    private String normalizeAndValidateImageUrl(String rawImageUrl) {
        String normalized = trimToNull(rawImageUrl);
        if (normalized == null) {
            return null;
        }
        if (normalized.length() > 500
                || !normalized.startsWith(ProductImageUploadService.PRODUCT_IMAGE_URL_PREFIX)
                || normalized.contains("..")
                || normalized.contains("\\")) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_URL",
                    "圖片路徑不合法，僅允許 /uploads/products/ 開頭之本機商品圖片路徑");
        }
        String filePart = normalized.substring(ProductImageUploadService.PRODUCT_IMAGE_URL_PREFIX.length());
        if (filePart.isEmpty() || filePart.contains("/") || filePart.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_URL",
                    "圖片路徑不合法，僅允許 /uploads/products/ 開頭之本機商品圖片路徑");
        }
        return normalized;
    }

    private BigDecimal scaleMoney(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.setScale(InventoryCostCalculator.MONEY_SCALE, InventoryCostCalculator.ROUNDING);
    }

    private String variantKey(String color, String size) {
        return color.toLowerCase(Locale.ROOT) + "\u0000" + size.toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private SkuResponse toSkuResponse(Sku sku) {
        return new SkuResponse(
                sku.getId(),
                sku.getSpuId(),
                sku.getInternalSkuCode(),
                sku.getColor(),
                sku.getSize(),
                sku.getDefaultRetailPrice(),
                sku.getImageUrl(),
                sku.getIsActive(),
                sku.getCreatedAt(),
                sku.getUpdatedAt()
        );
    }

    private SpuResponse toSpuResponse(Spu spu, List<SkuResponse> skus) {
        return new SpuResponse(
                spu.getId(),
                spu.getSpuCode(),
                spu.getName(),
                spu.getCategory(),
                spu.getDescription(),
                spu.getImageUrl(),
                spu.getIsActive(),
                spu.getCreatedAt(),
                spu.getUpdatedAt(),
                skus
        );
    }

    private SkuLookupItem toSkuLookupItem(SkuLookupRow row) {
        return new SkuLookupItem(
                row.getSkuId(),
                row.getSpuId(),
                row.getSpuCode(),
                row.getSpuName(),
                row.getInternalSkuCode(),
                row.getColor(),
                row.getSize(),
                row.getDefaultRetailPrice(),
                row.getImageUrl(),
                row.getIsActive(),
                row.getSupplierId(),
                row.getSupplierCode(),
                row.getSupplierName(),
                row.getSupplierSkuCode(),
                row.getReferencePurchasePrice()
        );
    }
}
