package com.inventiq.dto;

import java.util.List;

public record BulkImportSummaryDto(
        int importedCount,
        int skippedCount,
        int duplicateSkuCount,
        int salesDataPoints,
        long totalStockUploaded,
        List<String> duplicateSkus,
        List<String> invalidRows,
        List<ProductDto> products
) {}
