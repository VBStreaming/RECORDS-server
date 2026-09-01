package com.vbstreaming.records.domain.user.controller;

import com.vbstreaming.records.domain.user.dto.UserResponse;
import com.vbstreaming.records.domain.user.service.UserService;
import com.vbstreaming.records.global.response.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class UserController {
    private final UserService userService;

    @GetMapping("/users/me")
    ApiResponse<UserResponse> me() { return ApiResponse.success(userService.getMyProfile()); }

    @DeleteMapping("/users/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteMe(@Valid @RequestBody DeleteAccountRequest request) {
        userService.deleteMyAccount(request.password());
    }

    public record DeleteAccountRequest(@NotBlank String password) { }
}
