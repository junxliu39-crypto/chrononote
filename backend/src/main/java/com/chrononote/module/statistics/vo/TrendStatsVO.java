package com.chrononote.module.statistics.vo;

import java.util.List;

public record TrendStatsVO(
        String granularity,
        List<TrendPointVO> points
) {}
