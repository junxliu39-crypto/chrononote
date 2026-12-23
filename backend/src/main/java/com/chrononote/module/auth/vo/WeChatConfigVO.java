package com.chrononote.module.auth.vo;

public record WeChatConfigVO(
        String mode,
        String appId,
        String authorizeUrl
) {}
