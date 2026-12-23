package com.chrononote.module.account.vo;

import java.math.BigDecimal;

public record ReconcileResultVO(
        Long accountId,
        String accountName,
        BigDecimal snapshotBalance,
        BigDecimal ledgerCalculatedBalance,
        BigDecimal diff,
        boolean consistent
) {}
