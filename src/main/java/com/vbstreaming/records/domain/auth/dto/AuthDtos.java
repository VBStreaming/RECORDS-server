package com.vbstreaming.records.domain.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() { }

    public record SignupRequest(
            @NotBlank @Size(max = 50) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = "^[0-9]{5}$") String studentNumber,
            @NotBlank @Size(min = 10, max = 128) String password) { }

    public record LoginRequest(@NotBlank @Email @Size(max = 254) String email, @NotBlank String password) { }

    public record RefreshRequest(@NotBlank String refreshToken) { }

    public record EmailRequest(@NotBlank @Email @Size(max = 254) String email) { }

    public record EmailVerificationConfirmRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = "^[0-9]{5}$") String code) { }

    public record PasswordResetConfirmRequest(
            @NotBlank @Size(max = 256) String token,
            @NotBlank @Size(min = 10, max = 128) String newPassword) { }

    public record TokenResponse(String accessToken, String refreshToken, String tokenType,
                                int expiresIn, int refreshExpiresIn) { }
}
