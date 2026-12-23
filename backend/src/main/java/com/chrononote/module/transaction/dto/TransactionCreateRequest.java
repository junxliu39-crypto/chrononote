package com.chrononote.module.transaction.dto;

import com.chrononote.common.enums.TransactionType;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TransactionCreateRequest(
        @NotNull(message = "账本ID不能为空") Long bookId,
        @NotNull(message = "交易类型不能为空") TransactionType transactionType,
        @NotNull(message = "分类ID不能为空") Long categoryId,
        @NotNull(message = "账户ID不能为空") Long accountId,
        @NotNull(message = "金额不能为空")
        @DecimalMin(value = "0.01", message = "金额必须大于0")
        BigDecimal amount,
        @NotNull(message = "交易日期不能为空")
        @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
        LocalDateTime transactionDate,
        @Size(max = 200) String merchant,
        @Size(max = 500) String remark
) {}
