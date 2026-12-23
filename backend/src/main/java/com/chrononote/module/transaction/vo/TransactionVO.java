package com.chrononote.module.transaction.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TransactionVO(
        Long id,
        String transactionNo,
        Long bookId,
        Long userId,
        String transactionType,
        Long categoryId,
        String categoryName,
        String categoryIcon,
        String categoryColor,
        Long accountId,
        String accountName,
        Long fromAccountId,
        String fromAccountName,
        Long toAccountId,
        String toAccountName,
        BigDecimal amount,
        String currencyCode,
        LocalDateTime transactionDate,
        String merchant,
        String remark,
        String status,
        LocalDateTime createdAt
) {}
