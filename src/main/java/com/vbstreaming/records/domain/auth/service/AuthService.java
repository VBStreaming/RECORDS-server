package com.vbstreaming.records.domain.auth.service;

import com.vbstreaming.records.domain.auth.dto.AuthDtos;
import com.vbstreaming.records.domain.auth.entity.AuthEmailToken;
import com.vbstreaming.records.domain.auth.entity.AuthEmailTokenPurpose;
import com.vbstreaming.records.domain.user.dto.UserResponse;
import com.vbstreaming.records.domain.user.entity.User;
import com.vbstreaming.records.domain.user.repository.UserRepository;
import com.vbstreaming.records.domain.auth.repository.AuthTokenRepository;
import com.vbstreaming.records.domain.auth.repository.AuthEmailTokenRepository;
import com.vbstreaming.records.domain.auth.jwt.JwtTokenType;
import com.vbstreaming.records.global.exception.Errors;
import com.vbstreaming.records.global.exception.ApplicationException;
import com.vbstreaming.records.global.security.config.JwtProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration VERIFICATION_TTL = Duration.ofMinutes(10);
    private static final Duration PASSWORD_RESET_TTL = Duration.ofMinutes(30);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthTokenRepository authTokenRepository;
    private final AuthEmailTokenRepository emailTokens;
    private final AuthEmailService emailService;
    private final JwtProperties jwtProperties;

    @Transactional
    public UserResponse signup(AuthDtos.SignupRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.findByEmail(email).isPresent()) throw Errors.duplicateEmail();
        User user = new User(request.name().trim(), email, request.studentNumber(), passwordEncoder.encode(request.password()));
        try {
            user = users.saveAndFlush(user);
            String token = issueVerificationCode(user);
            try {
                emailService.sendVerification(user, token);
            } catch (MailException exception) {
                throw Errors.emailDeliveryFailed();
            }
            return UserResponse.from(user);
        } catch (DataIntegrityViolationException ex) {
            throw Errors.duplicateEmail();
        }
    }

    @Transactional
    public AuthDtos.TokenResponse login(AuthDtos.LoginRequest request) {
        User user = users.findByEmail(request.email().trim().toLowerCase(Locale.ROOT)).orElse(null);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw Errors.invalidCredentials();
        }
        if (!user.isEmailVerified()) throw Errors.emailNotVerified();
        return tokensFor(user);
    }

    @Transactional
    public AuthDtos.TokenResponse refresh(AuthDtos.RefreshRequest request) {
        var payload = authTokenRepository.parsePayload(request.refreshToken())
                .filter(value -> value.isType(JwtTokenType.REFRESH))
                .orElseThrow(Errors::invalidToken);
        User user = users.findById(payload.userId()).orElseThrow(Errors::invalidToken);
        if (!user.isEmailVerified()) throw Errors.emailNotVerified();
        if (!authTokenRepository.consumeRefreshToken(payload)) throw Errors.invalidToken();
        return tokensFor(user);
    }

    @Transactional
    public void requestEmailVerification(AuthDtos.EmailRequest request) {
        users.findByEmail(normalize(request.email())).filter(user -> !user.isEmailVerified()).ifPresent(user -> {
            Instant now = Instant.now();
            if (emailTokens.findByUserIdAndPurpose(user.getId(), AuthEmailTokenPurpose.EMAIL_VERIFICATION)
                    .filter(token -> token.getCreatedAt().isAfter(now.minusSeconds(60))).isPresent()) return;
            String token = issueVerificationCode(user);
            try {
                emailService.sendVerification(user, token);
            } catch (MailException ignored) { }
        });
    }

    @Transactional(noRollbackFor = ApplicationException.class)
    public AuthDtos.TokenResponse confirmEmailVerification(AuthDtos.EmailVerificationConfirmRequest request) {
        User user = users.findByEmail(normalize(request.email())).orElseThrow(Errors::invalidEmailToken);
        AuthEmailToken token = emailTokens.findByUserIdAndPurpose(user.getId(), AuthEmailTokenPurpose.EMAIL_VERIFICATION)
                .orElseThrow(Errors::invalidEmailToken);
        if (token.isExpired(Instant.now()) || token.hasTooManyFailedAttempts()) throw Errors.invalidEmailToken();
        if (!token.getTokenHash().equals(hash(user.getId() + ":" + request.code()))) {
            token.registerFailedAttempt();
            throw Errors.invalidEmailToken();
        }
        user.verifyEmail(Instant.now());
        emailTokens.delete(token);
        return tokensFor(user);
    }

    @Transactional
    public void requestPasswordReset(AuthDtos.EmailRequest request) {
        users.findByEmail(normalize(request.email())).ifPresent(user -> {
            String token = issueEmailToken(user, AuthEmailTokenPurpose.PASSWORD_RESET, PASSWORD_RESET_TTL);
            try {
                emailService.sendPasswordReset(user, token);
            } catch (MailException ignored) { }
        });
    }

    @Transactional
    public void confirmPasswordReset(AuthDtos.PasswordResetConfirmRequest request) {
        AuthEmailToken token = validEmailToken(request.token(), AuthEmailTokenPurpose.PASSWORD_RESET);
        User user = users.findById(token.getUserId()).orElseThrow(Errors::invalidEmailToken);
        user.changePassword(passwordEncoder.encode(request.newPassword()));
        authTokenRepository.revokeRefreshTokens(user.getId());
        emailTokens.delete(token);
    }

    private String issueEmailToken(User user, AuthEmailTokenPurpose purpose, Duration ttl) {
        Instant now = Instant.now();
        emailTokens.deleteExpiredBefore(now);
        emailTokens.deleteByUserIdAndPurpose(user.getId(), purpose);
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        emailTokens.save(new AuthEmailToken(user.getId(), purpose, hash(rawToken), now.plus(ttl)));
        return rawToken;
    }

    private String issueVerificationCode(User user) {
        Instant now = Instant.now();
        emailTokens.deleteExpiredBefore(now);
        emailTokens.deleteByUserIdAndPurpose(user.getId(), AuthEmailTokenPurpose.EMAIL_VERIFICATION);
        String code = "%05d".formatted(RANDOM.nextInt(100_000));
        emailTokens.save(new AuthEmailToken(user.getId(), AuthEmailTokenPurpose.EMAIL_VERIFICATION,
                hash(user.getId() + ":" + code), now.plus(VERIFICATION_TTL)));
        return code;
    }

    private AuthEmailToken validEmailToken(String rawToken, AuthEmailTokenPurpose purpose) {
        Instant now = Instant.now();
        AuthEmailToken token = emailTokens.findByTokenHashAndPurpose(hash(rawToken), purpose)
                .orElseThrow(Errors::invalidEmailToken);
        if (token.isExpired(now)) throw Errors.invalidEmailToken();
        return token;
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String normalize(String email) { return email.trim().toLowerCase(Locale.ROOT); }

    private AuthDtos.TokenResponse tokensFor(User user) {
        return new AuthDtos.TokenResponse(
                authTokenRepository.createAccessToken(user),
                authTokenRepository.createRefreshToken(user),
                "bearer",
                (int) jwtProperties.accessExpiration(),
                (int) jwtProperties.refreshExpiration());
    }

}
