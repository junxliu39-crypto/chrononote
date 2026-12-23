package com.chrononote.module.auth.dto;

import com.chrononote.common.enums.PhoneLoginType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record PhoneLoginRequest(
        @NotBlank(message = "手机号不能为空")
        @Pattern(regexp = "^1[3-9]\\d{9}$", message = "请输入正确的11位手机号")
        String phone,
        @NotNull(message = "登录方式不能为空")
        PhoneLoginType loginType,
        String code,
        String password
) {}
