package com.chrononote.config;

import com.chrononote.common.exception.BusinessException;
import com.chrononote.module.auth.client.WeChatOAuthClient;
import com.chrononote.module.auth.sms.SmsSender;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AuthFallbackConfig {

    @Bean
    @ConditionalOnMissingBean(SmsSender.class)
    public SmsSender unconfiguredSmsSender() {
        return (phone, scene, code) -> {
            throw new BusinessException(503, "短信服务未配置");
        };
    }

    @Bean
    @ConditionalOnMissingBean(WeChatOAuthClient.class)
    public WeChatOAuthClient unconfiguredWeChatOAuthClient() {
        return (code, nicknameHint, avatarHint) -> {
            throw new BusinessException(503, "微信登录未配置");
        };
    }
}
