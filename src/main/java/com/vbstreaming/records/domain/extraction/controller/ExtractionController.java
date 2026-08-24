package com.vbstreaming.records.domain.extraction.controller;

import com.vbstreaming.records.domain.extraction.dto.ExtractionDtos;
import com.vbstreaming.records.domain.extraction.service.ExtractionService;
import com.vbstreaming.records.global.response.ApiResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class ExtractionController {
    private final ExtractionService service;

    @PostMapping(value = "/assignment-extractions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ApiResponse<ExtractionDtos.Response> extract(@RequestParam("image") MultipartFile image) throws IOException {
        return ApiResponse.success(service.extract(image.getBytes(), image.getContentType()));
    }
}
