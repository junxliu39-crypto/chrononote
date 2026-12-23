package com.chrononote.module.account.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AccountAdjustRequest(
        @NotNull(message = "实际余额不能为空") BigDecimal actualBalance,
        @Size(max = 500, message = "调整原因最长500字符") String reason
) {}
