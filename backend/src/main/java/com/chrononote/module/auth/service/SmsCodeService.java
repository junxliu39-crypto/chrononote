package com.chrononote.module.auth.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.enums.SmsScene;
import com.chrononote.common.exception.BusinessException;
import com.chrononote.common.util.HashUtils;
import com.chrononote.module.auth.entity.AppSmsCode;
import com.chrononote.module.auth.entity.AppUser;
import com.chrononote.module.auth.mapper.AppSmsCodeMapper;
import com.chrononote.module.auth.mapper.AppUserMapper;
import com.chrononote.module.auth.sms.SmsSender;
import com.chrononote.module.auth.vo.SmsSendVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.regex.Pattern;

@Service
public class SmsCodeService {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AppSmsCodeMapper smsCodeMapper;
    private final AppUserMapper userMapper;
    private final SmsSender smsSender;
    private final TransactionTemplate requiresNewTx;
    private final boolean exposeDevCode;
    private final int ttlSeconds;
    private final int cooldownSeconds;
    private final int maxAttempts;

    public SmsCodeService(
            AppSmsCodeMapper smsCodeMapper,
            AppUserMapper userMapper,
            SmsSender smsSender,
            PlatformTransactionManager txManager,
            @Value("${chrononote.sms.expose-dev-code:false}") boolean exposeDevCode,
            @Value("${chrononote.sms.ttl-seconds:300}") int ttlSeconds,
            @Value("${chrononote.sms.cooldown-seconds:60}") int cooldownSeconds,
            @Value("${chrononote.sms.max-attempts:5}") int maxAttempts) {
        this.smsCodeMapper = smsCodeMapper;
        this.userMapper = userMapper;
        this.smsSender = smsSender;
        this.requiresNewTx = new TransactionTemplate(txManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.exposeDevCode = exposeDevCode;
        this.ttlSeconds = ttlSeconds;
        this.cooldownSeconds = cooldownSeconds;
        this.maxAttempts = maxAttempts;
    }

    public SmsSendVO sendCode(String phone, SmsScene scene) {
        if (phone == null || !PHONE_PATTERN.matcher(phone).matches()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请输入正确的11位手机号");
        }
        AppUser existing = userMapper.selectOne(new LambdaQueryWrapper<AppUser>()
                .eq(AppUser::getPhone, phone));
        if (scene == SmsScene.REGISTER && existing != null) {
            throw new BusinessException(ErrorCode.CONFLICT, "该手机号已注册，请直接登录");
        }
        if (scene == SmsScene.LOGIN && existing == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "该手机号尚未注册");
        }

        AppSmsCode latest = smsCodeMapper.selectOne(new LambdaQueryWrapper<AppSmsCode>()
                .eq(AppSmsCode::getPhone, phone)
                .eq(AppSmsCode::getScene, scene.name())
                .orderByDesc(AppSmsCode::getId)
                .last("LIMIT 1"));
        LocalDateTime now = LocalDateTime.now();
        if (latest != null && (latest.getCreatedAt() == null
                || latest.getCreatedAt().plusSeconds(cooldownSeconds).isAfter(now))) {
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS,
                    "验证码发送过于频繁，请" + cooldownSeconds + "秒后再试");
        }

        // Invalidate any older unused codes for this phone + scene so prior codes can never resurrect
        smsCodeMapper.update(null, new LambdaUpdateWrapper<AppSmsCode>()
                .eq(AppSmsCode::getPhone, phone)
                .eq(AppSmsCode::getScene, scene.name())
                .eq(AppSmsCode::getUsed, 0)
                .set(AppSmsCode::getUsed, 1));

        String rawCode = String.format("%06d", RANDOM.nextInt(1_000_000));
        AppSmsCode record = new AppSmsCode();
        record.setPhone(phone);
        record.setScene(scene.name());
        record.setCodeHash(HashUtils.sha256(rawCode));
        record.setExpiresAt(now.plusSeconds(ttlSeconds));
        record.setUsed(0);
        record.setAttemptCount(0);
        smsCodeMapper.insert(record);

        smsSender.sendCode(phone, scene, rawCode);
        return new SmsSendVO(cooldownSeconds, ttlSeconds, exposeDevCode ? rawCode : null);
    }

    public void verifyAndConsume(String phone, SmsScene scene, String code) {
        if (code == null || !code.matches("^\\d{6}$")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码为6位数字");
        }
        // Query the latest code regardless of `used` so an invalidated code never falls back to an older one
        AppSmsCode latest = smsCodeMapper.selectOne(new LambdaQueryWrapper<AppSmsCode>()
                .eq(AppSmsCode::getPhone, phone)
                .eq(AppSmsCode::getScene, scene.name())
                .orderByDesc(AppSmsCode::getId)
                .last("LIMIT 1"));
        LocalDateTime now = LocalDateTime.now();
        if (latest == null || latest.getUsed() == null || latest.getUsed() != 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码无效或已使用");
        }
        if (latest.getExpiresAt() == null || latest.getExpiresAt().isBefore(now)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码已过期，请重新获取");
        }
        if (latest.getAttemptCount() >= maxAttempts) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码错误次数过多，请重新获取");
        }

        byte[] candidate = HashUtils.sha256(code).getBytes(StandardCharsets.UTF_8);
        byte[] expected = latest.getCodeHash().getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(candidate, expected)) {
            Integer exhausted = requiresNewTx.execute(status -> {
                smsCodeMapper.update(null, new LambdaUpdateWrapper<AppSmsCode>()
                        .eq(AppSmsCode::getId, latest.getId())
                        .eq(AppSmsCode::getUsed, 0)
                        .setSql("attempt_count = attempt_count + 1"));
                return smsCodeMapper.update(null, new LambdaUpdateWrapper<AppSmsCode>()
                        .eq(AppSmsCode::getId, latest.getId())
                        .eq(AppSmsCode::getUsed, 0)
                        .ge(AppSmsCode::getAttemptCount, maxAttempts)
                        .set(AppSmsCode::getUsed, 1));
            });
            boolean locked = exhausted != null && exhausted > 0;
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    locked ? "验证码错误次数过多，请重新获取" : "验证码错误");
        }

        // Atomic conditional consume prevents concurrent replay (TOCTOU)
        int consumed = smsCodeMapper.update(null, new LambdaUpdateWrapper<AppSmsCode>()
                .eq(AppSmsCode::getId, latest.getId())
                .eq(AppSmsCode::getUsed, 0)
                .lt(AppSmsCode::getAttemptCount, maxAttempts)
                .gt(AppSmsCode::getExpiresAt, now)
                .set(AppSmsCode::getUsed, 1));
        if (consumed != 1) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码无效或已使用");
        }
    }
}
