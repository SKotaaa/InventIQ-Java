package com.inventiq.dto;

import java.math.BigDecimal;

public record SaleDto(
        String id,
        String userId,
        String productId,
        String date,
        BigDecimal actual,
        BigDecimal predicted
) {}
