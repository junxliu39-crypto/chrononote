package com.chrononote.module.auth.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.enums.OAuthProvider;
import com.chrononote.common.enums.PhoneLoginType;
import com.chrononote.common.enums.SmsScene;
import com.chrononote.common.exception.BusinessException;
import com.chrononote.common.util.HashUtils;
import com.chrononote.module.auth.client.WeChatOAuthClient;
import com.chrononote.module.auth.client.WeChatUserInfo;
import com.chrononote.module.auth.dto.*;
import com.chrononote.module.auth.entity.AppRefreshToken;
import com.chrononote.module.auth.entity.AppUser;
import com.chrononote.module.auth.entity.AppUserOauth;
import com.chrononote.module.auth.mapper.AppRefreshTokenMapper;
import com.chrononote.module.auth.mapper.AppUserMapper;
import com.chrononote.module.auth.mapper.AppUserOauthMapper;
import com.chrononote.module.auth.vo.AuthTokenVO;
import com.chrononote.module.auth.vo.SmsSendVO;
import com.chrononote.module.auth.vo.UserVO;
import com.chrononote.module.auth.vo.WeChatConfigVO;
import com.chrononote.security.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;

@Service
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AppUserMapper userMapper;
    private final AppRefreshTokenMapper refreshTokenMapper;
    private final AppUserOauthMapper userOauthMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final UserBootstrapService userBootstrapService;
    private final WeChatOAuthClient weChatOAuthClient;
    private final SmsCodeService smsCodeService;
    private final long refreshTokenTtlSeconds;
    private final String wechatMode;
    private final String wechatAppId;
    private final String wechatRedirectUri;

    public AuthService(
            AppUserMapper userMapper,
            AppRefreshTokenMapper refreshTokenMapper,
            AppUserOauthMapper userOauthMapper,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            UserBootstrapService userBootstrapService,
            WeChatOAuthClient weChatOAuthClient,
            SmsCodeService smsCodeService,
            @Value("${chrononote.jwt.refresh-token-ttl-seconds:1209600}") long refreshTokenTtlSeconds,
            @Value("${chrononote.wechat.mode:mock}") String wechatMode,
            @Value("${chrononote.wechat.app-id:mock_app_id}") String wechatAppId,
            @Value("${chrononote.wechat.redirect-uri:http://localhost:5173/login}") String wechatRedirectUri) {
        this.userMapper = userMapper;
        this.refreshTokenMapper = refreshTokenMapper;
        this.userOauthMapper = userOauthMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.userBootstrapService = userBootstrapService;
        this.weChatOAuthClient = weChatOAuthClient;
        this.smsCodeService = smsCodeService;
        this.refreshTokenTtlSeconds = refreshTokenTtlSeconds;
        this.wechatMode = wechatMode;
        this.wechatAppId = wechatAppId;
        this.wechatRedirectUri = wechatRedirectUri;
    }

    @Transactional(rollbackFor = Exception.class)
    public AuthTokenVO register(RegisterRequest req) {
        AppUser existing = userMapper.selectOne(new LambdaQueryWrapper<AppUser>()
                .eq(AppUser::getUsername, req.username().trim()));
        if (existing != null) {
            throw new BusinessException(ErrorCode.CONFLICT, "用户名已存在");
        }
        AppUser user = new AppUser();
        user.setUsername(req.username().trim());
        user.setNickname((req.nickname() != null && !req.nickname().isBlank())
                ? req.nickname().trim()
                : req.username().trim());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setBaseCurrency("CNY");
        user.setTimezone("Asia/Shanghai");
        user.setStatus(1);
        user.setDeleted(0);
        userMapper.insert(user);

        userBootstrapService.initializeNewUser(user.getId());
        return issueTokenPair(user, true);
    }

    @Transactional(rollbackFor = Exception.class)
    public AuthTokenVO login(LoginRequest req) {
        AppUser user = userMapper.selectOne(new LambdaQueryWrapper<AppUser>()
                .eq(AppUser::getUsername, req.username().trim()));
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())
                || user.getPasswordHash() == null
                || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        return issueTokenPair(user, false);
    }

    public WeChatConfigVO getWeChatConfig() {
        String authorizeUrl = "oauth".equalsIgnoreCase(wechatMode)
                ? "https://open.weixin.qq.com/connect/oauth2/authorize?appid="
                + URLEncoder.encode(wechatAppId, StandardCharsets.UTF_8)
                + "&redirect_uri=" + URLEncoder.encode(wechatRedirectUri, StandardCharsets.UTF_8)
                + "&response_type=code&scope=snsapi_userinfo&state=chrononote#wechat_redirect"
                : null;
        return new WeChatConfigVO(wechatMode, wechatAppId, authorizeUrl);
    }

    @Transactional(rollbackFor = Exception.class)
    public AuthTokenVO weChatLogin(WeChatLoginRequest req) {
        WeChatUserInfo wxUser = weChatOAuthClient.exchangeCode(req.code(), req.nickname(), req.avatarUrl());
        AppUserOauth oauth = userOauthMapper.selectOne(new LambdaQueryWrapper<AppUserOauth>()
                .eq(AppUserOauth::getProvider, OAuthProvider.WECHAT.name())
                .eq(AppUserOauth::getOpenId, wxUser.openId()));

        if (oauth != null) {
            AppUser existing = userMapper.selectById(oauth.getUserId());
            if (existing == null || !Integer.valueOf(1).equals(existing.getStatus())) {
                throw new BusinessException(ErrorCode.UNAUTHORIZED, "关联账号不存在或已禁用");
            }
            return issueTokenPair(existing, false);
        }

        String shortId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        AppUser user = new AppUser();
        user.setUsername("wx_" + shortId);
        user.setNickname(wxUser.nickname() != null && !wxUser.nickname().isBlank()
                ? wxUser.nickname()
                : "拾光用户");
        user.setPasswordHash(null);
        user.setAvatarUrl(wxUser.avatarUrl());
        user.setBaseCurrency("CNY");
        user.setTimezone("Asia/Shanghai");
        user.setStatus(1);
        user.setDeleted(0);
        userMapper.insert(user);

        AppUserOauth binding = new AppUserOauth();
        binding.setUserId(user.getId());
        binding.setProvider(OAuthProvider.WECHAT.name());
        binding.setOpenId(wxUser.openId());
        binding.setUnionId(wxUser.unionId());
        binding.setNickname(user.getNickname());
        binding.setAvatarUrl(user.getAvatarUrl());
        userOauthMapper.insert(binding);

        userBootstrapService.initializeNewUser(user.getId());
        return issueTokenPair(user, true);
    }

    public SmsSendVO sendSms(SmsSendRequest req) {
        return smsCodeService.sendCode(req.phone().trim(), req.scene());
    }

    @Transactional(rollbackFor = Exception.class)
    public AuthTokenVO phoneRegister(PhoneRegisterRequest req) {
        String phone = req.phone().trim();
        AppUser existing = userMapper.selectOne(new LambdaQueryWrapper<AppUser>()
                .eq(AppUser::getPhone, phone));
        if (existing != null) {
            throw new BusinessException(ErrorCode.CONFLICT, "该手机号已注册");
        }
        smsCodeService.verifyAndConsume(phone, SmsScene.REGISTER, req.code().trim());

        AppUser user = new AppUser();
        user.setUsername("p_" + phone);
        user.setPhone(phone);
        user.setNickname((req.nickname() != null && !req.nickname().isBlank())
                ? req.nickname().trim()
                : "用户" + phone.substring(7));
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setBaseCurrency("CNY");
        user.setTimezone("Asia/Shanghai");
        user.setStatus(1);
        user.setDeleted(0);
        userMapper.insert(user);

        userBootstrapService.initializeNewUser(user.getId());
        return issueTokenPair(user, true);
    }

    @Transactional(rollbackFor = Exception.class)
    public AuthTokenVO phoneLogin(PhoneLoginRequest req) {
        String phone = req.phone().trim();
        AppUser user = userMapper.selectOne(new LambdaQueryWrapper<AppUser>()
                .eq(AppUser::getPhone, phone));
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "该手机号尚未注册或已禁用");
        }
        if (req.loginType() == PhoneLoginType.SMS_CODE) {
            smsCodeService.verifyAndConsume(phone, SmsScene.LOGIN, req.code() == null ? null : req.code().trim());
        } else {
            if (req.password() == null || req.password().isBlank()
                    || user.getPasswordHash() == null
                    || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
                throw new BusinessException(ErrorCode.UNAUTHORIZED, "手机号或密码错误");
            }
        }
        return issueTokenPair(user, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public AuthTokenVO refresh(RefreshTokenRequest req) {
        String hash = HashUtils.sha256(req.refreshToken().trim());
        LocalDateTime now = LocalDateTime.now();
        AppRefreshToken stored = refreshTokenMapper.selectOne(new LambdaQueryWrapper<AppRefreshToken>()
                .eq(AppRefreshToken::getTokenHash, hash));
        if (stored == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "刷新令牌无效或已过期");
        }
        // Atomic conditional revoke prevents concurrent refresh token rotation race (TOCTOU)
        int updated = refreshTokenMapper.update(null, new LambdaUpdateWrapper<AppRefreshToken>()
                .eq(AppRefreshToken::getId, stored.getId())
                .eq(AppRefreshToken::getRevoked, 0)
                .gt(AppRefreshToken::getExpiresAt, now)
                .set(AppRefreshToken::getRevoked, 1));
        if (updated != 1) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "刷新令牌无效或已过期");
        }

        AppUser user = userMapper.selectById(stored.getUserId());
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户不存在或已禁用");
        }
        return issueTokenPair(user, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void logout(LogoutRequest req) {
        if (req == null || req.refreshToken() == null || req.refreshToken().isBlank()) {
            return;
        }
        String hash = HashUtils.sha256(req.refreshToken().trim());
        refreshTokenMapper.update(null, new LambdaUpdateWrapper<AppRefreshToken>()
                .eq(AppRefreshToken::getTokenHash, hash)
                .set(AppRefreshToken::getRevoked, 1));
    }

    public UserVO getProfile(Long userId) {
        AppUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return toUserVO(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public UserVO updateProfile(Long userId, UpdateProfileRequest req) {
        AppUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        if (req.nickname() != null && !req.nickname().isBlank()) {
            user.setNickname(req.nickname().trim());
        }
        // Phone binding requires SMS verification via registration/dedicated flow; never mutate phone here
        if (req.email() != null) {
            user.setEmail(req.email().trim().isEmpty() ? null : req.email().trim());
        }
        if (req.timezone() != null && !req.timezone().isBlank()) {
            user.setTimezone(req.timezone().trim());
        }
        userMapper.updateById(user);
        return toUserVO(user);
    }

    @Transactional(rollbackFor = Exception.class)
    public void changePassword(Long userId, ChangePasswordRequest req) {
        AppUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        if (user.getPasswordHash() != null && !user.getPasswordHash().isBlank()) {
            if (req.oldPassword() == null || req.oldPassword().isBlank()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "请输入原密码");
            }
            if (!passwordEncoder.matches(req.oldPassword(), user.getPasswordHash())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "原密码不正确");
            }
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userMapper.updateById(user);

        refreshTokenMapper.update(null, new LambdaUpdateWrapper<AppRefreshToken>()
                .eq(AppRefreshToken::getUserId, userId)
                .set(AppRefreshToken::getRevoked, 1));
    }

    private AuthTokenVO issueTokenPair(AppUser user, Boolean isNewUser) {
        String accessToken = jwtTokenProvider.createAccessToken(user.getId(), user.getUsername());
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String rawRefreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        AppRefreshToken refreshEntity = new AppRefreshToken();
        refreshEntity.setUserId(user.getId());
        refreshEntity.setTokenHash(HashUtils.sha256(rawRefreshToken));
        refreshEntity.setExpiresAt(LocalDateTime.now().plusSeconds(refreshTokenTtlSeconds));
        refreshEntity.setRevoked(0);
        refreshTokenMapper.insert(refreshEntity);

        return new AuthTokenVO(
                accessToken,
                rawRefreshToken,
                jwtTokenProvider.getAccessTokenTtlSeconds(),
                isNewUser,
                toUserVO(user)
        );
    }

    private UserVO toUserVO(AppUser user) {
        return new UserVO(
                user.getId(),
                user.getUsername(),
                user.getNickname(),
                user.getPhone(),
                user.getEmail(),
                user.getAvatarUrl(),
                user.getBaseCurrency(),
                user.getTimezone(),
                user.getPasswordHash() != null && !user.getPasswordHash().isBlank()
        );
    }
}
