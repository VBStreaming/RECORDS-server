package com.vbstreaming.records.domain.user.service;

import com.vbstreaming.records.domain.auth.repository.CurrentActorProvider;
import com.vbstreaming.records.domain.user.dto.UserResponse;
import com.vbstreaming.records.domain.user.repository.UserRepository;
import com.vbstreaming.records.global.exception.Errors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository users;
    private final CurrentActorProvider currentActorProvider;

    @Transactional(readOnly = true)
    public UserResponse getMyProfile() {
        return users.findById(currentActorProvider.getCurrentActor().userId())
                .map(UserResponse::from)
                .orElseThrow(Errors::invalidToken);
    }
}
