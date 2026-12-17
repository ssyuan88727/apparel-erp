package com.apparel.erp.catalog.service;

import com.apparel.erp.catalog.domain.Supplier;
import com.apparel.erp.catalog.dto.CreateSupplierRequest;
import com.apparel.erp.catalog.dto.SupplierResponse;
import com.apparel.erp.catalog.dto.UpdateSupplierRequest;
import com.apparel.erp.catalog.mapper.SupplierMapper;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.response.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SupplierService {

    private final SupplierMapper supplierMapper;

    public PageResponse<SupplierResponse> listSuppliers(String keyword, Boolean isActive, Integer page, Integer size) {
        int normalizedPage = PageResponse.normalizePage(page);
        int normalizedSize = PageResponse.normalizeSize(size);
        String trimmedKeyword = trimToNull(keyword);

        long total = supplierMapper.countByCondition(trimmedKeyword, isActive);
        if (total == 0) {
            return PageResponse.of(Collections.emptyList(), normalizedPage, normalizedSize, 0);
        }

        int offset = PageResponse.calculateOffset(normalizedPage, normalizedSize);
        List<SupplierResponse> items = supplierMapper.selectPageByCondition(trimmedKeyword, isActive, offset, normalizedSize)
                .stream()
                .map(this::toResponse)
                .toList();
        return PageResponse.of(items, normalizedPage, normalizedSize, total);
    }

    @Transactional(rollbackFor = Exception.class)
    public SupplierResponse createSupplier(CreateSupplierRequest request) {
        String supplierCode = request.supplierCode().trim();
        if (supplierMapper.findBySupplierCode(supplierCode).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "DUPLICATE_SUPPLIER_CODE",
                    "廠商代碼已存在：" + supplierCode);
        }

        Supplier supplier = new Supplier();
        supplier.setSupplierCode(supplierCode);
        supplier.setName(request.name().trim());
        supplier.setContactName(trimToNull(request.contactName()));
        supplier.setPhone(trimToNull(request.phone()));
        supplier.setBankAccount(trimToNull(request.bankAccount()));
        supplier.setNote(trimToNull(request.note()));
        supplier.setIsActive(true);
        supplierMapper.insert(supplier);

        Supplier saved = supplierMapper.findById(supplier.getId()).orElseThrow();
        return toResponse(saved);
    }

    @Transactional(rollbackFor = Exception.class)
    public SupplierResponse updateSupplier(Long supplierId, UpdateSupplierRequest request) {
        Supplier existing = supplierMapper.findById(supplierId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "SUPPLIER_NOT_FOUND",
                        "找不到指定的廠商：" + supplierId));

        existing.setName(request.name().trim());
        existing.setContactName(trimToNull(request.contactName()));
        existing.setPhone(trimToNull(request.phone()));
        existing.setBankAccount(trimToNull(request.bankAccount()));
        existing.setNote(trimToNull(request.note()));
        existing.setIsActive(request.isActive());
        supplierMapper.update(existing);

        Supplier updated = supplierMapper.findById(supplierId).orElseThrow();
        return toResponse(updated);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private SupplierResponse toResponse(Supplier supplier) {
        return new SupplierResponse(
                supplier.getId(),
                supplier.getSupplierCode(),
                supplier.getName(),
                supplier.getContactName(),
                supplier.getPhone(),
                supplier.getBankAccount(),
                supplier.getNote(),
                supplier.getIsActive(),
                supplier.getCreatedAt(),
                supplier.getUpdatedAt()
        );
    }
}
