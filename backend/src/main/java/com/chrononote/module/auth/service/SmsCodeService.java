package com.chrononote.module.auth.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
        if (latest != null && latest.getCreatedAt() != null
                && latest.getCreatedAt().plusSeconds(cooldownSeconds).isAfter(now)) {
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS, "验证码发送过于频繁，请60秒后再试");
        }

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
        AppSmsCode latest = smsCodeMapper.selectOne(new LambdaQueryWrapper<AppSmsCode>()
                .eq(AppSmsCode::getPhone, phone)
                .eq(AppSmsCode::getScene, scene.name())
                .eq(AppSmsCode::getUsed, 0)
                .orderByDesc(AppSmsCode::getId)
                .last("LIMIT 1"));
        if (latest == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码无效或已使用");
        }
        if (latest.getExpiresAt() == null || latest.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码已过期，请重新获取");
        }
        if (latest.getAttemptCount() >= maxAttempts) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "验证码错误次数过多，请重新获取");
        }

        String candidateHash = HashUtils.sha256(code);
        if (!candidateHash.equals(latest.getCodeHash())) {
            int nextAttempts = latest.getAttemptCount() + 1;
            int nextUsed = nextAttempts >= maxAttempts ? 1 : 0;
            // Persist attempt increment even if caller transaction rolls back
            requiresNewTx.executeWithoutResult(status ->
                    smsCodeMapper.updateById(buildAttemptUpdate(latest.getId(), nextAttempts, nextUsed)));
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    nextUsed == 1 ? "验证码错误次数过多，请重新获取" : "验证码错误");
        }

        latest.setUsed(1);
        smsCodeMapper.updateById(latest);
    }

    private AppSmsCode buildAttemptUpdate(Long id, int attempts, int used) {
        AppSmsCode u = new AppSmsCode();
        u.setId(id);
        u.setAttemptCount(attempts);
        u.setUsed(used);
        return u;
    }
}
