package com.chrononote.module.auth.client;

import com.chrononote.common.util.HashUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"local", "dev", "test"})
@ConditionalOnProperty(name = "chrononote.wechat.mode", havingValue = "mock")
public class MockWeChatOAuthClient implements WeChatOAuthClient {

    @Override
    public WeChatUserInfo exchangeCode(String code, String nicknameHint, String avatarHint) {
        String stableHash = HashUtils.sha256(code.trim()).substring(0, 16);
        String openId = "mock_openid_" + stableHash;
        String nickname = (nicknameHint != null && !nicknameHint.isBlank())
                ? nicknameHint.trim()
                : "拾光用户";
        return new WeChatUserInfo(openId, null, nickname, avatarHint);
    }
}
