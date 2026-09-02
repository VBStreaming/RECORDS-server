package com.vbstreaming.records.domain.extraction.controller;

import com.vbstreaming.records.domain.extraction.dto.ExtractionDtos;
import com.vbstreaming.records.domain.extraction.service.ExtractionService;
import com.vbstreaming.records.global.response.ApiResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class ExtractionController {
    private final ExtractionService service;

    @PostMapping(value = "/assignment-extractions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ApiResponse<ExtractionDtos.Response> extract(@RequestParam("image") MultipartFile image,
                                                 @RequestHeader(value = "X-Extraction-Batch-Id", required = false) String extractionBatchId,
                                                 @RequestHeader(value = "X-Client-Image-Id", required = false) String imageId,
                                                 @RequestHeader(value = "X-Image-Index", required = false) Integer imageIndex) throws IOException {
        return ApiResponse.success(service.extract(image.getBytes(), image.getContentType(),
                extractionBatchId == null || extractionBatchId.isBlank() ? java.util.UUID.randomUUID().toString() : extractionBatchId,
                imageId == null || imageId.isBlank() ? java.util.UUID.randomUUID().toString() : imageId,
                imageIndex == null ? 0 : Math.max(0, imageIndex)));
    }
}
