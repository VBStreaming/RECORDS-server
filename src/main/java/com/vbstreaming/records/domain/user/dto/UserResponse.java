package com.vbstreaming.records.domain.user.dto;

import com.vbstreaming.records.domain.user.entity.User;
import java.util.UUID;

public record UserResponse(UUID id, String name, String email, String studentNumber, boolean emailVerified) {
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getStudentNumber(), user.isEmailVerified());
    }
}
