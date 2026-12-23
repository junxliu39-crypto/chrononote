package com.chrononote.module.auth.vo;

public record AuthTokenVO(
        String accessToken,
        String refreshToken,
        long expiresIn,
        Boolean isNewUser,
        UserVO user
) {}
