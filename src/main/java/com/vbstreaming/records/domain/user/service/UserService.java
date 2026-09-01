package com.vbstreaming.records.domain.user.service;

import com.vbstreaming.records.domain.auth.repository.CurrentActorProvider;
import com.vbstreaming.records.domain.auth.repository.AuthTokenRepository;
import com.vbstreaming.records.domain.user.dto.UserResponse;
import com.vbstreaming.records.domain.user.entity.User;
import com.vbstreaming.records.domain.user.repository.UserRepository;
import com.vbstreaming.records.global.exception.Errors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository users;
    private final CurrentActorProvider currentActorProvider;
    private final AuthTokenRepository authTokens;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public UserResponse getMyProfile() {
        return users.findById(currentActorProvider.getCurrentActor().userId())
                .map(UserResponse::from)
                .orElseThrow(Errors::invalidToken);
    }

    @Transactional
    public UserResponse updateMyProfile(String name, String studentNumber) {
        var user = currentUser();
        user.updateProfile(name.trim(), studentNumber);
        return UserResponse.from(user);
    }

    @Transactional
    public void changeMyPassword(String currentPassword, String newPassword) {
        var user = currentUser();
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) throw Errors.invalidPassword();
        user.changePassword(passwordEncoder.encode(newPassword));
        authTokens.revokeRefreshTokens(user.getId());
    }

    @Transactional
    public void deleteMyAccount(String password) {
        var user = currentUser();
        if (!passwordEncoder.matches(password, user.getPasswordHash())) throw Errors.invalidPassword();
        users.delete(user);
        users.flush();
    }

    private User currentUser() {
        return users.findById(currentActorProvider.getCurrentActor().userId()).orElseThrow(Errors::invalidToken);
    }
}
