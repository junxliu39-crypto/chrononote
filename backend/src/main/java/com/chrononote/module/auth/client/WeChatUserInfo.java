package com.chrononote.module.auth.client;

public record WeChatUserInfo(
        String openId,
        String unionId,
        String nickname,
        String avatarUrl
) {}
