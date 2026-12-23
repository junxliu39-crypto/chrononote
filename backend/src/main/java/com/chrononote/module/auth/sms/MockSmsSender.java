package com.chrononote.module.auth.sms;

import com.chrononote.common.enums.SmsScene;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class MockSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(MockSmsSender.class);

    @Override
    public void sendCode(String phone, SmsScene scene, String code) {
        String maskedPhone = phone.length() == 11
                ? phone.substring(0, 3) + "****" + phone.substring(7)
                : phone;
        log.info("[SMS-DEV] scene={}, phone={}, code={}", scene, maskedPhone, code);
    }
}
