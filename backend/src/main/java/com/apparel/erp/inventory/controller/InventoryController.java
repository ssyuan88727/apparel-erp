package com.apparel.erp.inventory.controller;

import com.apparel.erp.common.response.ApiResponse;
import com.apparel.erp.common.response.PageResponse;
import com.apparel.erp.inventory.dto.InventoryLedgerItem;
import com.apparel.erp.inventory.dto.InventoryOverviewItem;
import com.apparel.erp.inventory.service.InventoryQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inventories")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryQueryService inventoryQueryService;

    @GetMapping
    public ApiResponse<PageResponse<InventoryOverviewItem>> listInventories(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean shortageOnly,
            @RequestParam(required = false) Boolean isActive,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(inventoryQueryService.listInventories(keyword, shortageOnly, isActive, page, size));
    }

    @GetMapping("/{skuId}/ledger")
    public ApiResponse<PageResponse<InventoryLedgerItem>> listSkuLedger(
            @PathVariable Long skuId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(inventoryQueryService.listSkuLedger(skuId, page, size));
    }
}
