package com.chrononote.module.account.dto;

import com.chrononote.common.enums.AccountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record AccountCreateRequest(
        @NotNull(message = "账本ID不能为空") Long bookId,
        @NotBlank(message = "账户名称不能为空")
        @Size(max = 100, message = "账户名称最长100字符")
        String accountName,
        @NotNull(message = "账户类型不能为空") AccountType accountType,
        BigDecimal initialBalance,
        @Size(max = 100) String icon,
        @Size(max = 20) String color,
        Boolean isDefault,
        Boolean isHidden
) {}
