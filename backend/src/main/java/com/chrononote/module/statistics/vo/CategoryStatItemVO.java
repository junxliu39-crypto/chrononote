package com.chrononote.module.statistics.vo;

import java.math.BigDecimal;

public record CategoryStatItemVO(
        Long categoryId,
        String categoryName,
        String icon,
        String color,
        BigDecimal amount,
        BigDecimal percentage,
        long count
) {}
