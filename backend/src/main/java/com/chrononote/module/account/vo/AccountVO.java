package com.chrononote.module.account.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AccountVO(
        Long id,
        Long bookId,
        String accountName,
        String accountType,
        String currencyCode,
        BigDecimal initialBalance,
        BigDecimal currentBalance,
        String icon,
        String color,
        Integer isDefault,
        Integer isHidden,
        Integer status,
        LocalDateTime createdAt
) {}
