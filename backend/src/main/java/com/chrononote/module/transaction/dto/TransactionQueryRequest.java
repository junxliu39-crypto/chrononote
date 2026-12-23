package com.chrononote.module.transaction.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TransactionQueryRequest(
        Long bookId,
        LocalDate startDate,
        LocalDate endDate,
        String type,
        Long categoryId,
        Long accountId,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        String keyword,
        boolean includeReversed,
        long pageNum,
        long pageSize
) {}
