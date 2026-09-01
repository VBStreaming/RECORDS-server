package com.vbstreaming.records.domain.auth.service;

import com.vbstreaming.records.domain.auth.entity.AuthEmailTokenPurpose;
import com.vbstreaming.records.domain.auth.repository.AuthEmailTokenRepository;
import com.vbstreaming.records.domain.user.entity.User;
import com.vbstreaming.records.domain.user.repository.UserRepository;
import com.vbstreaming.records.global.config.RecordsProperties;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class AuthEmailService {
    private final JavaMailSender mailSender;
    private final RecordsProperties properties;
    private final MeterRegistry meters;

    public AuthEmailService(JavaMailSender mailSender, RecordsProperties properties, MeterRegistry meters,
                            AuthEmailTokenRepository tokens, UserRepository users) {
        this.mailSender = mailSender;
        this.properties = properties;
        this.meters = meters;
        Gauge.builder("records.email.tokens.active", tokens,
                        value -> value.countByPurposeAndExpiresAtAfter(AuthEmailTokenPurpose.EMAIL_VERIFICATION, Instant.now()))
                .tag("type", "verification").register(meters);
        Gauge.builder("records.email.tokens.active", tokens,
                        value -> value.countByPurposeAndExpiresAtAfter(AuthEmailTokenPurpose.PASSWORD_RESET, Instant.now()))
                .tag("type", "password_reset").register(meters);
        Gauge.builder("records.email.users.unverified", users, UserRepository::countByEmailVerifiedAtIsNull)
                .register(meters);
    }

    public void sendVerification(User user, String code) {
        send("verification", user.getEmail(), "RECORDS 이메일 인증",
                "RECORDS 이메일 인증 코드입니다.\n\n"
                        + code
                        + "\n\n앱의 인증 화면에 5자리 코드를 입력해주세요. 이 코드는 10분 동안 유효합니다.");
    }

    public void sendPasswordReset(User user, String token) {
        send("password_reset", user.getEmail(), "RECORDS 비밀번호 재설정",
                "아래 링크에서 비밀번호를 재설정해주세요.\n\n"
                        + properties.appBaseUrl() + "/reset-password?token=" + token
                        + "\n\n이 링크는 30분 동안 유효합니다.");
    }

    private void send(String type, String to, String subject, String body) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            if (!properties.mailFrom().isBlank()) message.setFrom(properties.mailFrom());
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            meters.counter("records.email.delivery", "type", type, "outcome", "success").increment();
        } catch (RuntimeException exception) {
            meters.counter("records.email.delivery", "type", type, "outcome", "failure").increment();
            log.warn("Email delivery failed type={} reason={}", type, exception.getMessage());
            throw exception;
        }
    }
}
