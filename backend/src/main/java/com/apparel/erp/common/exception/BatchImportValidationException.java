package com.apparel.erp.common.exception;

import lombok.Getter;

import java.util.List;

@Getter
public class BatchImportValidationException extends RuntimeException {

    private static final String DEFAULT_CODE = "SHOPEE_IMPORT_VALIDATION_FAILED";

    private final String code = DEFAULT_CODE;
    private final String phase;
    private final List<UnknownStatusError> unknownOrderStatuses;
    private final List<UnboundMappingError> unboundMappings;
    private final List<StockShortageError> stockShortages;

    public BatchImportValidationException(
            String phase,
            String message,
            List<UnknownStatusError> unknownOrderStatuses,
            List<UnboundMappingError> unboundMappings,
            List<StockShortageError> stockShortages) {
        super(message);
        this.phase = phase;
        this.unknownOrderStatuses = unknownOrderStatuses != null ? unknownOrderStatuses : List.of();
        this.unboundMappings = unboundMappings != null ? unboundMappings : List.of();
        this.stockShortages = stockShortages != null ? stockShortages : List.of();
    }

    public record UnknownStatusError(String platformOrderNo, String rawStatus) {
    }

    public record UnboundMappingError(
            String shopeeItemModelCode,
            String shopeeItemName,
            String shopeeModelName) {
    }

    public record StockShortageError(
            String platformOrderNo,
            String internalSkuCode,
            int requiredQty,
            int currentOnHand,
            int shortageQty) {
    }
}
