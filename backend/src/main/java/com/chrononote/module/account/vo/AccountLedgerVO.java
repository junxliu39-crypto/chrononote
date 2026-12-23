package com.chrononote.module.account.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AccountLedgerVO(
        Long id,
        Long bookId,
        Long accountId,
        Long transactionId,
        String ledgerType,
        String direction,
        BigDecimal amount,
        String currencyCode,
        BigDecimal balanceBefore,
        BigDecimal balanceAfter,
        String remark,
        LocalDateTime createdAt
) {}
