package com.vbstreaming.records.domain.auth.controller;

import com.vbstreaming.records.domain.auth.dto.AuthDtos;
import com.vbstreaming.records.domain.auth.service.AuthService;
import com.vbstreaming.records.domain.user.dto.UserResponse;
import com.vbstreaming.records.global.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AuthController {
    private final AuthService auth;

    @PostMapping("/auth/signup")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<UserResponse> signup(@Valid @RequestBody AuthDtos.SignupRequest request) {
        return ApiResponse.created(auth.signup(request));
    }

    @PostMapping("/auth/login")
    ApiResponse<AuthDtos.TokenResponse> login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        return ApiResponse.success(auth.login(request));
    }

    @PostMapping("/auth/refresh")
    ApiResponse<AuthDtos.TokenResponse> refresh(@Valid @RequestBody AuthDtos.RefreshRequest request) {
        return ApiResponse.success(auth.refresh(request));
    }

    @PostMapping("/auth/email-verification/request")
    ApiResponse<Void> requestEmailVerification(@Valid @RequestBody AuthDtos.EmailRequest request) {
        auth.requestEmailVerification(request);
        return ApiResponse.success();
    }

    @PostMapping("/auth/email-verification/confirm")
    ApiResponse<AuthDtos.TokenResponse> confirmEmailVerification(
            @Valid @RequestBody AuthDtos.EmailVerificationConfirmRequest request) {
        return ApiResponse.success(auth.confirmEmailVerification(request));
    }

    @PostMapping("/auth/password-reset/request")
    ApiResponse<Void> requestPasswordReset(@Valid @RequestBody AuthDtos.EmailRequest request) {
        auth.requestPasswordReset(request);
        return ApiResponse.success();
    }

    @PostMapping("/auth/password-reset/confirm")
    ApiResponse<Void> confirmPasswordReset(@Valid @RequestBody AuthDtos.PasswordResetConfirmRequest request) {
        auth.confirmPasswordReset(request);
        return ApiResponse.success();
    }
}
