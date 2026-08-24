package com.vbstreaming.records.domain.assignment.controller;

import com.vbstreaming.records.domain.assignment.dto.AssignmentDtos;
import com.vbstreaming.records.domain.assignment.service.AssignmentService;
import com.vbstreaming.records.domain.auth.repository.CurrentActorProvider;
import com.vbstreaming.records.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DashboardController {
    private final AssignmentService service;
    private final CurrentActorProvider currentActorProvider;

    @GetMapping("/dashboard")
    ApiResponse<AssignmentDtos.DashboardResponse> dashboard() {
        return ApiResponse.success(service.dashboard(currentActorProvider.getCurrentActor().userId()));
    }
}
