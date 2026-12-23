package com.chrononote.module.account.vo;

import java.math.BigDecimal;
import java.util.List;

public record AccountSummaryVO(
        BigDecimal totalBalance,
        List<AccountVO> accounts
) {}
