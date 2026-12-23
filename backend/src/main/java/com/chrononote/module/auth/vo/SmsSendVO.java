package com.chrononote.module.auth.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record SmsSendVO(
        int cooldownSeconds,
        int expiresInSeconds,
        String devCode
) {}
