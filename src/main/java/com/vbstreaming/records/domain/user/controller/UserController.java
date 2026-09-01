package com.vbstreaming.records.domain.user.controller;

import com.vbstreaming.records.domain.user.dto.UserResponse;
import com.vbstreaming.records.domain.user.service.UserService;
import com.vbstreaming.records.global.response.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class UserController {
    private final UserService userService;

    @GetMapping("/users/me")
    ApiResponse<UserResponse> me() { return ApiResponse.success(userService.getMyProfile()); }

    @PatchMapping("/users/me")
    ApiResponse<UserResponse> updateMe(@Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.success(userService.updateMyProfile(request.name(), request.studentNumber()));
    }

    @PatchMapping("/users/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        userService.changeMyPassword(request.currentPassword(), request.newPassword());
    }

    @DeleteMapping("/users/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteMe(@Valid @RequestBody DeleteAccountRequest request) {
        userService.deleteMyAccount(request.password());
    }

    public record DeleteAccountRequest(@NotBlank String password) { }
    public record UpdateProfileRequest(@NotBlank @Size(max = 50) String name,
                                       @NotBlank @Pattern(regexp = "^[0-9]{5}$") String studentNumber) { }
    public record ChangePasswordRequest(@NotBlank String currentPassword,
                                        @NotBlank @Size(min = 10, max = 128) String newPassword) { }
}
