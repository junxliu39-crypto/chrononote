package com.chrononote.module.statistics.vo;

import java.math.BigDecimal;

public record OverviewStatsVO(
        BigDecimal totalIncome,
        BigDecimal totalExpense,
        BigDecimal balance,
        BigDecimal savingsRate,
        long transactionCount
) {}
