package com.vbstreaming.records.domain.assignment.controller;

import com.vbstreaming.records.domain.assignment.dto.AssignmentDtos;
import com.vbstreaming.records.domain.assignment.service.AssignmentService;
import com.vbstreaming.records.domain.auth.repository.CurrentActorProvider;
import com.vbstreaming.records.global.exception.Errors;
import com.vbstreaming.records.global.response.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/assignments")
@RequiredArgsConstructor
public class AssignmentController {
    private final AssignmentService service;
    private final CurrentActorProvider currentActorProvider;

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<AssignmentDtos.Response> create(@Valid @RequestBody AssignmentDtos.CreateRequest request) {
        return ApiResponse.created(service.create(currentActorProvider.getCurrentActor().userId(), request));
    }

    @PostMapping("/batch") @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<List<AssignmentDtos.Response>> createBatch(@Valid @RequestBody AssignmentDtos.BatchCreateRequest request,
                                                            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ApiResponse.created(service.createBatch(currentActorProvider.getCurrentActor().userId(), request, idempotencyKey));
    }

    @GetMapping
    ApiResponse<List<AssignmentDtos.Response>> list(
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @NotNull LocalDate from,
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @NotNull LocalDate to,
            @RequestParam(required = false) Boolean completed) {
        if (from.isAfter(to) || from.plusDays(61).isBefore(to)) {
            throw Errors.validation();
        }
        return ApiResponse.success(service.list(currentActorProvider.getCurrentActor().userId(), from, to, completed));
    }

    @GetMapping("/{id}") ApiResponse<AssignmentDtos.Response> get(@PathVariable UUID id) {
        return ApiResponse.success(service.get(currentActorProvider.getCurrentActor().userId(), id));
    }

    @PostMapping("/{id}/share") @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<AssignmentDtos.ShareResponse> share(@PathVariable UUID id) {
        return ApiResponse.created(service.createShare(currentActorProvider.getCurrentActor().userId(), id));
    }

    @PatchMapping("/{id}") ApiResponse<AssignmentDtos.Response> update(@PathVariable UUID id, @Valid @RequestBody AssignmentDtos.UpdateRequest request) {
        return ApiResponse.success(service.update(currentActorProvider.getCurrentActor().userId(), id, request));
    }

    @PutMapping("/{id}/completion") ApiResponse<AssignmentDtos.Response> completion(@PathVariable UUID id, @Valid @RequestBody AssignmentDtos.CompletionRequest request) {
        return ApiResponse.success(service.completion(currentActorProvider.getCurrentActor().userId(), id, request.completed()));
    }

    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id) { service.delete(currentActorProvider.getCurrentActor().userId(), id); }

}
