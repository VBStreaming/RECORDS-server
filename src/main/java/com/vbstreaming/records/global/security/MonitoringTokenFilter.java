package com.vbstreaming.records.global.security;

import com.vbstreaming.records.global.config.RecordsProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

final class MonitoringTokenFilter extends OncePerRequestFilter {
    static final String HEADER = "X-Monitoring-Token";
    private static final String PATH = "/internal/metrics";
    private final RecordsProperties properties;

    MonitoringTokenFilter(RecordsProperties properties) {
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !PATH.equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String expected = properties.monitoringToken();
        String actual = request.getHeader(HEADER);
        if (!StringUtils.hasText(expected) || !StringUtils.hasText(actual)
                || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8))) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        filterChain.doFilter(request, response);
    }
}
