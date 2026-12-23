package com.chrononote.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WeChatLoginRequest(
        @NotBlank(message = "微信授权code不能为空") String code,
        @Size(max = 64, message = "昵称最长64位") String nickname,
        @Size(max = 500, message = "头像地址过长") String avatarUrl
) {}
