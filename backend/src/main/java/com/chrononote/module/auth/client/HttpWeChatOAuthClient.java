package com.chrononote.module.auth.client;

import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;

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
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofSeconds(5).toMillis());
        factory.setReadTimeout((int) Duration.ofSeconds(8).toMillis());
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public WeChatUserInfo exchangeCode(String code, String nicknameHint, String avatarHint) {
        String trimmedCode = code == null ? "" : code.trim();
        if (trimmedCode.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "微信授权code不能为空");
        }
        try {
            JsonNode tokenJson = restClient.get()
                    .uri("https://api.weixin.qq.com/sns/oauth2/access_token?appid={appid}&secret={secret}&code={code}&grant_type=authorization_code",
                            appId, appSecret, trimmedCode)
                    .retrieve()
                    .body(JsonNode.class);
            if (tokenJson == null
                    || tokenJson.path("errcode").asInt(0) != 0
                    || tokenJson.path("openid").asText("").isBlank()
                    || tokenJson.path("access_token").asText("").isBlank()) {
                throw new BusinessException(ErrorCode.UNAUTHORIZED, "微信授权校验失败");
            }
            String accessToken = tokenJson.path("access_token").asText();
            String openId = tokenJson.path("openid").asText();
            String unionId = tokenJson.path("unionid").asText(null);

            JsonNode userJson = restClient.get()
                    .uri("https://api.weixin.qq.com/sns/userinfo?access_token={token}&openid={openid}&lang=zh_CN",
                            accessToken, openId)
                    .retrieve()
                    .body(JsonNode.class);
            if (userJson != null && userJson.path("errcode").asInt(0) != 0) {
                userJson = null;
            }
            String nickname = (userJson != null && !userJson.path("nickname").asText("").isBlank())
                    ? userJson.path("nickname").asText()
                    : (nicknameHint != null && !nicknameHint.isBlank() ? nicknameHint : "拾光用户");
            String avatarUrl = (userJson != null && !userJson.path("headimgurl").asText("").isBlank())
                    ? userJson.path("headimgurl").asText()
                    : avatarHint;
            return new WeChatUserInfo(openId, unionId, nickname, avatarUrl);
        } catch (RestClientException ex) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "微信服务调用失败，请稍后重试");
        }
    }
}
