package com.chrononote.module.transaction.dto;

import com.chrononote.common.enums.TransactionType;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TransactionUpdateRequest(
        @NotNull(message = "交易类型不能为空") TransactionType transactionType,
        Long categoryId,
        Long accountId,
        Long fromAccountId,
        Long toAccountId,
        @NotNull(message = "金额不能为空")
        @DecimalMin(value = "0.01", message = "金额必须大于0")
        BigDecimal amount,
        @NotNull(message = "交易日期不能为空")
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        LocalDateTime transactionDate,
        @Size(max = 200) String merchant,
        @Size(max = 500) String remark
) {}
