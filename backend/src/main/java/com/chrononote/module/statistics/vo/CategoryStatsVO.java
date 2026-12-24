package com.chrononote.module.statistics.vo;

import java.math.BigDecimal;
import java.util.List;

public record CategoryStatsVO(
        BigDecimal totalAmount,
        List<CategoryStatItemVO> items
) {}
