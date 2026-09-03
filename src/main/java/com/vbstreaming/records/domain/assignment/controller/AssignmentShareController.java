package com.vbstreaming.records.domain.assignment.controller;

import com.vbstreaming.records.domain.assignment.dto.AssignmentDtos;
import com.vbstreaming.records.domain.assignment.service.AssignmentService;
import com.vbstreaming.records.domain.auth.repository.CurrentActorProvider;
import com.vbstreaming.records.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/shared-assignments")
@RequiredArgsConstructor
public class AssignmentShareController {
    private final AssignmentService service;
    private final CurrentActorProvider currentActorProvider;

    @GetMapping("/{token}")
    ApiResponse<AssignmentDtos.SharedResponse> get(@PathVariable String token) {
        return ApiResponse.success(service.getShared(token));
    }

    @PostMapping("/{token}/add") @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<AssignmentDtos.Response> add(@PathVariable String token) {
        return ApiResponse.created(service.addShared(currentActorProvider.getCurrentActor().userId(), token));
    }
}
