package com.chrononote.module.auth.vo;

public record UserVO(
        Long id,
        String username,
        String nickname,
        String phone,
        String email,
        String avatarUrl,
        String baseCurrency,
        String timezone,
        boolean hasPassword
) {}
