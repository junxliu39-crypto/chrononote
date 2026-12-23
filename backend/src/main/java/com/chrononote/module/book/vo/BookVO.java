package com.chrononote.module.book.vo;

import java.time.LocalDateTime;

public record BookVO(
        Long id,
        String bookName,
        String bookType,
        Long ownerUserId,
        String baseCurrency,
        String description,
        Integer isDefault,
        Integer status,
        LocalDateTime createdAt
) {}
