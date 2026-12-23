package com.chrononote.module.auth.client;

public interface WeChatOAuthClient {
    WeChatUserInfo exchangeCode(String code, String nicknameHint, String avatarHint);
}
