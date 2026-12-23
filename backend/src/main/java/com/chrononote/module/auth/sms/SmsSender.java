package com.chrononote.module.auth.sms;

import com.chrononote.common.enums.SmsScene;

public interface SmsSender {
    void sendCode(String phone, SmsScene scene, String code);
}
