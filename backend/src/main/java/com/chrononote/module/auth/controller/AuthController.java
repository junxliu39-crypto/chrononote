package com.chrononote.module.auth.controller;

import com.chrononote.common.api.ApiResponse;
import com.chrononote.module.auth.dto.*;
import com.chrononote.module.auth.service.AuthService;
import com.chrononote.module.auth.vo.AuthTokenVO;
import com.chrononote.module.auth.vo.SmsSendVO;
import com.chrononote.module.auth.vo.UserVO;
import com.chrononote.module.auth.vo.WeChatConfigVO;
import com.chrononote.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ApiResponse<AuthTokenVO> register(@Valid @RequestBody RegisterRequest req) {
        return ApiResponse.ok(authService.register(req));
    }

    @PostMapping("/login")
    public ApiResponse<AuthTokenVO> login(@Valid @RequestBody LoginRequest req) {
        return ApiResponse.ok(authService.login(req));
    }

    @GetMapping("/wechat/config")
    public ApiResponse<WeChatConfigVO> weChatConfig() {
        return ApiResponse.ok(authService.getWeChatConfig());
    }

    @PostMapping("/wechat/login")
    public ApiResponse<AuthTokenVO> weChatLogin(@Valid @RequestBody WeChatLoginRequest req) {
        return ApiResponse.ok(authService.weChatLogin(req));
    }

    @PostMapping("/sms/send")
    public ApiResponse<SmsSendVO> sendSms(@Valid @RequestBody SmsSendRequest req) {
        return ApiResponse.ok(authService.sendSms(req));
    }

    @PostMapping("/phone/register")
    public ApiResponse<AuthTokenVO> phoneRegister(@Valid @RequestBody PhoneRegisterRequest req) {
        return ApiResponse.ok(authService.phoneRegister(req));
    }

    @PostMapping("/phone/login")
    public ApiResponse<AuthTokenVO> phoneLogin(@Valid @RequestBody PhoneLoginRequest req) {
        return ApiResponse.ok(authService.phoneLogin(req));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthTokenVO> refresh(@Valid @RequestBody RefreshTokenRequest req) {
        return ApiResponse.ok(authService.refresh(req));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestBody(required = false) LogoutRequest req) {
        authService.logout(req);
        return ApiResponse.ok();
    }

    @GetMapping("/profile")
    public ApiResponse<UserVO> profile(@AuthenticationPrincipal CurrentUser currentUser) {
        return ApiResponse.ok(authService.getProfile(currentUser.userId()));
    }

    @PutMapping("/profile")
    public ApiResponse<UserVO> updateProfile(
            @AuthenticationPrincipal CurrentUser currentUser,
            @Valid @RequestBody UpdateProfileRequest req) {
        return ApiResponse.ok(authService.updateProfile(currentUser.userId(), req));
    }

    @PutMapping("/password")
    public ApiResponse<Void> changePassword(
            @AuthenticationPrincipal CurrentUser currentUser,
            @Valid @RequestBody ChangePasswordRequest req) {
        authService.changePassword(currentUser.userId(), req);
        return ApiResponse.ok();
    }
}
