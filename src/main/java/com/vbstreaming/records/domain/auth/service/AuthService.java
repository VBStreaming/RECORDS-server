package com.vbstreaming.records.domain.auth.service;

import com.vbstreaming.records.domain.auth.dto.AuthDtos;
import com.vbstreaming.records.domain.user.dto.UserResponse;
import com.vbstreaming.records.domain.user.entity.User;
import com.vbstreaming.records.domain.user.repository.UserRepository;
import com.vbstreaming.records.domain.auth.repository.AuthTokenRepository;
import com.vbstreaming.records.global.exception.Errors;
import com.vbstreaming.records.global.security.config.JwtProperties;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthTokenRepository authTokenRepository;
    private final JwtProperties jwtProperties;

    @Transactional
    public UserResponse signup(AuthDtos.SignupRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.findByEmail(email).isPresent()) throw Errors.duplicateEmail();
        User user = new User(request.name().trim(), email, request.studentNumber(), passwordEncoder.encode(request.password()));
        try {
            return UserResponse.from(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException ex) {
            throw Errors.duplicateEmail();
        }
    }

    @Transactional(readOnly = true)
    public AuthDtos.TokenResponse login(AuthDtos.LoginRequest request) {
        User user = users.findByEmail(request.email().trim().toLowerCase(Locale.ROOT)).orElse(null);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw Errors.invalidCredentials();
        }
        return new AuthDtos.TokenResponse(authTokenRepository.createAccessToken(user), "bearer", (int) jwtProperties.accessExpiration());
    }

}
