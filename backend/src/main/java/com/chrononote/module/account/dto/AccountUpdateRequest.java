package com.chrononote.module.account.dto;

import com.chrononote.common.enums.AccountType;
import jakarta.validation.constraints.Size;

public record AccountUpdateRequest(
        @Size(max = 100, message = "账户名称最长100字符") String accountName,
        AccountType accountType,
        @Size(max = 100) String icon,
        @Size(max = 20) String color,
        Boolean isDefault,
        Boolean isHidden
) {}
