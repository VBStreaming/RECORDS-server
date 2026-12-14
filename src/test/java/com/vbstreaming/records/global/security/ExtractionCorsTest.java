package com.vbstreaming.records.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.vbstreaming.records.domain.extraction.controller.ExtractionController;
import com.vbstreaming.records.domain.extraction.service.ExtractionService;
import com.vbstreaming.records.global.config.RecordsProperties;
import com.vbstreaming.records.global.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ExtractionController.class)
@EnableWebSecurity
@Import(SecurityConfig.class)
@EnableConfigurationProperties(RecordsProperties.class)
@ActiveProfiles("test")
class ExtractionCorsTest {
    @Autowired MockMvc mvc;
    @MockitoBean ExtractionService extractionService;
    @MockitoBean JwtTokenProvider jwtTokenProvider;

    @Test
    void preflightAllowsAllImageUploadHeaders() throws Exception {
        String origin = "http://localhost:5173";
        String[] headers = {"authorization", "content-type", "x-client-image-id", "x-extraction-batch-id", "x-image-index"};

        var response = mvc.perform(options("/assignment-extractions")
                        .header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, String.join(",", headers)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin))
                .andReturn().getResponse();

        assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS).split(",\\s*"))
                .containsExactlyInAnyOrder(headers);
    }
}
