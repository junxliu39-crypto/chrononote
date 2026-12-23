package com.chrononote.module.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @Size(max = 64, message = "昵称最长64位") String nickname,
        @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "请输入正确的11位手机号") String phone,
        @Email(message = "邮箱格式不正确") @Size(max = 128) String email,
        @Size(max = 64) String timezone
) {}
