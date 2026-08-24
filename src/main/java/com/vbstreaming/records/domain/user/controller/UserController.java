package com.vbstreaming.records.domain.user.controller;

import com.vbstreaming.records.domain.user.dto.UserResponse;
import com.vbstreaming.records.domain.user.service.UserService;
import com.vbstreaming.records.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class UserController {
    private final UserService userService;

    @GetMapping("/users/me")
    ApiResponse<UserResponse> me() { return ApiResponse.success(userService.getMyProfile()); }
}
