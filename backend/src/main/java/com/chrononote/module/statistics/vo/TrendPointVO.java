package com.chrononote.module.statistics.vo;

import java.math.BigDecimal;

public record TrendPointVO(
        String label,
        BigDecimal income,
        BigDecimal expense,
        BigDecimal balance
) {}
