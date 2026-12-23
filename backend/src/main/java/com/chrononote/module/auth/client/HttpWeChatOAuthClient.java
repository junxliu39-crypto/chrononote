package com.chrononote.module.auth.client;

import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@ConditionalOnProperty(name = "chrononote.wechat.mode", havingValue = "oauth")
public class HttpWeChatOAuthClient implements WeChatOAuthClient {

    private final String appId;
    private final String appSecret;
    private final RestClient restClient;

    public HttpWeChatOAuthClient(
            @Value("${chrononote.wechat.app-id}") String appId,
            @Value("${chrononote.wechat.app-secret}") String appSecret) {
        this.appId = appId;
        this.appSecret = appSecret;
        this.restClient = RestClient.create();
    }

    @Override
    public WeChatUserInfo exchangeCode(String code, String nicknameHint, String avatarHint) {
        JsonNode tokenJson = restClient.get()
                .uri("https://api.weixin.qq.com/sns/oauth2/access_token?appid={appid}&secret={secret}&code={code}&grant_type=authorization_code",
                        appId, appSecret, code)
                .retrieve()
                .body(JsonNode.class);
        if (tokenJson == null || tokenJson.has("errcode") || !tokenJson.has("openid")) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "微信授权校验失败");
        }
        String accessToken = tokenJson.path("access_token").asText();
        String openId = tokenJson.path("openid").asText();
        String unionId = tokenJson.has("unionid") ? tokenJson.path("unionid").asText() : null;

        JsonNode userJson = restClient.get()
                .uri("https://api.weixin.qq.com/sns/userinfo?access_token={token}&openid={openid}&lang=zh_CN",
                        accessToken, openId)
                .retrieve()
                .body(JsonNode.class);
        String nickname = (userJson != null && userJson.has("nickname"))
                ? userJson.path("nickname").asText()
                : (nicknameHint != null && !nicknameHint.isBlank() ? nicknameHint : "拾光用户");
        String avatarUrl = (userJson != null && userJson.has("headimgurl"))
                ? userJson.path("headimgurl").asText()
                : avatarHint;
        return new WeChatUserInfo(openId, unionId, nickname, avatarUrl);
    }
}
