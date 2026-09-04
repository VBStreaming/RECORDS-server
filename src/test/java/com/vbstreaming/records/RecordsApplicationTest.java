package com.vbstreaming.records;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import java.util.Base64;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.security.spec.ECGenParameterSpec;
import org.bouncycastle.jce.interfaces.ECPublicKey;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import com.vbstreaming.records.domain.assignment.entity.Assignment;
import com.vbstreaming.records.domain.assignment.repository.AssignmentRepository;
import com.vbstreaming.records.domain.notification.entity.Notification;
import com.vbstreaming.records.domain.notification.entity.NotificationType;
import com.vbstreaming.records.domain.notification.repository.NotificationRepository;
import com.vbstreaming.records.domain.notification.repository.NotificationPushSubscriptionRepository;
import com.vbstreaming.records.domain.notification.service.NotificationService;
import com.vbstreaming.records.domain.user.repository.UserRepository;
import org.mockito.ArgumentCaptor;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class RecordsApplicationTest {
    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired MockMvc mvc;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired NotificationRepository notificationRepository;
    @Autowired NotificationPushSubscriptionRepository pushSubscriptionRepository;
    @Autowired NotificationService notificationService;
    @Autowired UserRepository userRepository;
    @MockitoBean JavaMailSender mailSender;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("records.monitoring-token", () -> "test-monitoring-token");
    }

    @Test
    void signupLoginAndProtectedEndpointUseEnvelope() throws Exception {
        mvc.perform(post("/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"테스트학생","email":"student@example.com","studentNumber":"10311","password":"example-password"}
                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.email").value("student@example.com"))
                .andExpect(jsonPath("$.data.emailVerified").value(false))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"student@example.com","password":"example-password"}
                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("EMAIL_NOT_VERIFIED"));

        mvc.perform(post("/auth/email-verification/request").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@example.com\"}"))
                .andExpect(status().isOk());
        ArgumentCaptor<SimpleMailMessage> verificationMail = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(1)).send(verificationMail.capture());
        String verificationCode = mailVerificationCode(verificationMail.getValue());
        assertTrue(verificationCode.matches("[0-9]{5}"));
        String wrongVerificationCode = verificationCode.equals("99999") ? "00000" : "99999";
        mvc.perform(post("/auth/email-verification/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@example.com\",\"code\":\"" + wrongVerificationCode + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_OR_EXPIRED_EMAIL_TOKEN"));
        mvc.perform(post("/auth/email-verification/confirm").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@example.com\",\"code\":\"" + verificationCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isString())
                .andExpect(jsonPath("$.data.refreshToken").isString());

        String response = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"student@example.com","password":"example-password"}
                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isString())
                .andExpect(jsonPath("$.data.refreshToken").isString())
                .andExpect(jsonPath("$.data.refreshExpiresIn").value(1209600))
                .andReturn().getResponse().getContentAsString();
        String token = response.replaceFirst(".*\\\"accessToken\\\":\\\"([^\\\"]+).*", "$1");
        String refreshToken = response.replaceFirst(".*\\\"refreshToken\\\":\\\"([^\\\"]+).*", "$1");
        mvc.perform(get("/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentNumber").value("10311"));

        String rotated = mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isString())
                .andExpect(jsonPath("$.data.refreshToken").isString())
                .andReturn().getResponse().getContentAsString();
        String rotatedAccessToken = rotated.replaceFirst(".*\\\"accessToken\\\":\\\"([^\\\"]+).*", "$1");
        String rotatedRefreshToken = rotated.replaceFirst(".*\\\"refreshToken\\\":\\\"([^\\\"]+).*", "$1");
        mvc.perform(get("/users/me").header("Authorization", "Bearer " + rotatedAccessToken))
                .andExpect(status().isOk());
        mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
        mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + rotatedRefreshToken + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void healthReadinessUsesFlywayDatabase() throws Exception {
        mvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").value("3.1.0"))
                .andExpect(jsonPath("$.paths['/assignments']").exists());
        mvc.perform(get("/internal/metrics"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/metrics").header("X-Monitoring-Token", "test-monitoring-token"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("records_openai_calls_total")));
    }

    @Test
    void assignmentAccessIsScopedToAuthenticatedUser() throws Exception {
        String ownerToken = tokenFor("owner@example.com", "10312");
        String assignment = mvc.perform(post("/assignments").header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title":"수학 프린트","subject":"MATH","dueAt":"2030-08-08T23:00:00+09:00"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.deadlineLabel").value("D-" + java.time.temporal.ChronoUnit.DAYS.between(
                        java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")), java.time.LocalDate.of(2030, 8, 8))))
                .andReturn().getResponse().getContentAsString();
        String assignmentId = assignment.replaceFirst(".*\\\"id\\\":\\\"([^\\\"]+).*", "$1");
        String otherToken = tokenFor("other@example.com", "10313");
        mvc.perform(get("/assignments/" + assignmentId).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("ASSIGNMENT_NOT_FOUND"));
        mvc.perform(get("/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
    }

    @Test
    void assignmentShareCanBeViewedPubliclyAndAddedToAnotherAccount() throws Exception {
        String ownerToken = tokenFor("share-owner@example.com", "10324");
        String assignment = mvc.perform(post("/assignments").header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title":"공유할 과제","subject":"수학","dueAt":"2030-08-08T18:00:00+09:00","notificationsEnabled":false}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String assignmentId = assignment.replaceFirst(".*\\\"id\\\":\\\"([^\\\"]+).*", "$1");
        String share = mvc.perform(post("/assignments/" + assignmentId + "/share")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.token").isString())
                .andExpect(jsonPath("$.data.expiresAt").isString())
                .andReturn().getResponse().getContentAsString();
        String shareToken = share.replaceFirst(".*\\\"token\\\":\\\"([^\\\"]+).*", "$1");

        mvc.perform(get("/shared-assignments/" + shareToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("공유할 과제"))
                .andExpect(jsonPath("$.data.subject").value("수학"));

        String recipientToken = tokenFor("share-recipient@example.com", "10325");
        mvc.perform(post("/shared-assignments/" + shareToken + "/add")
                        .header("Authorization", "Bearer " + recipientToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("공유할 과제"))
                .andExpect(jsonPath("$.data.subject").value("수학"));

        String replacementShare = mvc.perform(post("/assignments/" + assignmentId + "/share")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String replacementToken = replacementShare.replaceFirst(".*\\\"token\\\":\\\"([^\\\"]+).*", "$1");
        mvc.perform(get("/shared-assignments/" + shareToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("ASSIGNMENT_SHARE_NOT_FOUND"));
        mvc.perform(get("/shared-assignments/" + replacementToken))
                .andExpect(status().isOk());
    }

    @Test
    void routingAndDisabledExtractionUseApiEnvelope() throws Exception {
        String token = tokenFor("extraction@example.com", "10316");
        mvc.perform(get("/not-an-api").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        mvc.perform(post("/health"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));

        MockMultipartFile image = new MockMultipartFile("image", "task.png", "image/png", Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="));
        mvc.perform(multipart("/assignment-extractions").file(image).header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("AI_EXTRACTION_DISABLED"));
    }

    @Test
    void explicitNullPatchIsRejectedAndDeleteHasNoBody() throws Exception {
        String token = tokenFor("mutation@example.com", "10317");
        String assignment = mvc.perform(post("/assignments").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title":"삭제할 과제","subject":"ETC","dueAt":"2030-08-08T23:00:00+09:00","notificationsEnabled":false}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.notificationsEnabled").value(false))
                .andReturn().getResponse().getContentAsString();
        String assignmentId = assignment.replaceFirst(".*\\\"id\\\":\\\"([^\\\"]+).*", "$1");
        assertTrue(notificationRepository.findAll().stream()
                .noneMatch(notification -> notification.getAssignmentId().toString().equals(assignmentId)));
        mvc.perform(patch("/assignments/" + assignmentId).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":null}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        mvc.perform(delete("/assignments/" + assignmentId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    void batchAssignmentCreationPersistsStartDatesAndIsIdempotent() throws Exception {
        String token = tokenFor("batch@example.com", "10321");
        String body = """
                {"extractionBatchId":"batch-1","assignments":[
                  {"clientAssignmentId":"draft-1","sourceImageId":"image-1","title":"수학 문제집","subject":"수학","startDate":"2030-08-01","dueDate":"2030-08-05","dueTime":"18:00","reminderEnabled":true},
                  {"clientAssignmentId":"draft-2","sourceImageId":"image-1","title":"영어 단어","subject":"영어","startDate":null,"dueDate":"2030-08-06","dueTime":null,"reminderEnabled":false}
                ]}
                """;
        long before = assignmentRepository.count();
        String first = mvc.perform(post("/assignments/batch").header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "batch-key-1").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data", org.hamcrest.Matchers.hasSize(2)))
                .andExpect(jsonPath("$.data[0].startDate").value("2030-08-01"))
                .andExpect(jsonPath("$.data[1].startDate").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data[0].dueTime").value("18:00:00"))
                .andExpect(jsonPath("$.data[1].dueTime").value(org.hamcrest.Matchers.nullValue()))
                .andReturn().getResponse().getContentAsString();
        assertEquals(before + 2, assignmentRepository.count());

        String replay = mvc.perform(post("/assignments/batch").header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "batch-key-1").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertEquals(before + 2, assignmentRepository.count());
        assertEquals(first, replay);

        mvc.perform(post("/assignments/batch").header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "batch-key-invalid").contentType(MediaType.APPLICATION_JSON).content("""
                                {"extractionBatchId":"batch-invalid","assignments":[{"clientAssignmentId":"draft-invalid","title":"잘못된 기간","subject":"수학","startDate":"2030-08-07","dueDate":"2030-08-06","dueTime":"18:00","reminderEnabled":true}]}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        assertEquals(before + 2, assignmentRepository.count());
    }

    @Test
    void notificationSchedulesFollowDeadlineAndPreferenceChanges() throws Exception {
        String token = tokenFor("notifications@example.com", "10318");
        LocalDate dueDate = LocalDate.now(ZoneId.of("Asia/Seoul")).plusDays(10);
        String assignment = mvc.perform(post("/assignments").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title":"알림 테스트","subject":"수학","dueAt":"%sT23:00:00+09:00"}
                                """.formatted(dueDate)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.notificationsEnabled").value(true))
                .andReturn().getResponse().getContentAsString();
        String assignmentId = assignment.replaceFirst(".*\\\"id\\\":\\\"([^\\\"]+).*", "$1");

        List<Notification> initial = notificationRepository.findAll().stream()
                .filter(notification -> notification.getAssignmentId().toString().equals(assignmentId)).toList();
        assertEquals(5, initial.size());
        assertTrue(initial.stream().anyMatch(notification -> notification.getOffsetMinutes() == -7));
        assertTrue(initial.stream().anyMatch(notification -> notification.getOffsetMinutes() == -1));
        assertTrue(initial.stream().anyMatch(notification -> notification.getOffsetMinutes() == 0));
        assertTrue(initial.stream().anyMatch(notification -> notification.getOffsetMinutes() == 60));
        assertEquals("알림 테스트 마감까지 7일 남았습니다.", initial.stream()
                .filter(notification -> notification.getType() == NotificationType.D_MINUS_7).findFirst().orElseThrow().getMessage());
        assertEquals("알림 테스트 마감까지 4일 남았습니다.", initial.stream()
                .filter(notification -> notification.getType() == NotificationType.D_MINUS_4).findFirst().orElseThrow().getMessage());
        assertEquals("알림 테스트 마감이 내일입니다.", initial.stream()
                .filter(notification -> notification.getType() == NotificationType.D_MINUS_1).findFirst().orElseThrow().getMessage());
        assertEquals("알림 테스트 마감이 오늘입니다.", initial.stream()
                .filter(notification -> notification.getType() == NotificationType.D_DAY).findFirst().orElseThrow().getMessage());
        assertEquals("알림 테스트 마감까지 1시간 남았습니다.", initial.stream()
                .filter(notification -> notification.getType() == NotificationType.BEFORE_DEADLINE).findFirst().orElseThrow().getMessage());

        mvc.perform(patch("/assignments/" + assignmentId).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notificationsEnabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.notificationsEnabled").value(false));
        assertTrue(notificationRepository.findAll().stream()
                .noneMatch(notification -> notification.getAssignmentId().toString().equals(assignmentId)
                        && notification.getDeliveredAt() == null));

        Instant enabledAt = Instant.now();
        mvc.perform(patch("/assignments/" + assignmentId).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notificationsEnabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.notificationsEnabled").value(true));
        List<Notification> enabled = notificationRepository.findAll().stream()
                .filter(notification -> notification.getAssignmentId().toString().equals(assignmentId)).toList();
        assertEquals(5, enabled.size());
        assertTrue(enabled.stream().allMatch(notification -> notification.getScheduledAt().isAfter(enabledAt)));

        mvc.perform(patch("/assignments/" + assignmentId).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"알림 테스트 수정\"}"))
                .andExpect(status().isOk());
        List<Notification> rebuilt = notificationRepository.findAll().stream()
                .filter(notification -> notification.getAssignmentId().toString().equals(assignmentId)).toList();
        assertEquals(5, rebuilt.size());
        assertEquals(rebuilt.size(), rebuilt.stream()
                .map(notification -> notification.getType() + ":" + notification.getOffsetMinutes() + ":" + notification.getDueAt())
                .distinct().count());

        mvc.perform(get("/notifications/preferences").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.beforeDeadlineMinutes").value(60));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/notifications/preferences")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"beforeDeadlineMinutes\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.beforeDeadlineMinutes").value(30));

        List<Notification> changedPreference = notificationRepository.findAll().stream()
                .filter(notification -> notification.getAssignmentId().toString().equals(assignmentId)).toList();
        assertEquals(5, changedPreference.size());
        assertTrue(changedPreference.stream().anyMatch(notification -> notification.getOffsetMinutes() == 30));
        assertTrue(changedPreference.stream().noneMatch(notification -> notification.getOffsetMinutes() == 60));

        LocalDate changedDate = dueDate.plusDays(1);
        Instant dueAtChangedAt = Instant.now();
        mvc.perform(patch("/assignments/" + assignmentId).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dueAt\":\"%sT22:00:00+09:00\"}".formatted(changedDate)))
                .andExpect(status().isOk());
        List<Notification> changedDeadline = notificationRepository.findAll().stream()
                .filter(notification -> notification.getAssignmentId().toString().equals(assignmentId)).toList();
        assertEquals(5, changedDeadline.size());
        assertTrue(changedDeadline.stream().allMatch(notification -> notification.getDueAt().toString().startsWith(changedDate.toString())));
        assertTrue(changedDeadline.stream().allMatch(notification -> notification.getScheduledAt().isAfter(dueAtChangedAt)));
    }

    @Test
    void dueNotificationsAreDeliveredByTheSchedulerService() throws Exception {
        String token = tokenFor("notification-delivery@example.com", "10319");
        Instant dueAt = Instant.now().plusSeconds(864000);
        String assignment = mvc.perform(post("/assignments").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title":"곧 마감되는 과제","subject":"수학","dueAt":"%s"}
                                """.formatted(dueAt)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String assignmentId = assignment.replaceFirst(".*\\\"id\\\":\\\"([^\\\"]+).*", "$1");
        Assignment saved = assignmentRepository.findById(java.util.UUID.fromString(assignmentId)).orElseThrow();
        Instant now = Instant.now();
        notificationRepository.save(new Notification(saved.getUserId(), saved.getId(), NotificationType.BEFORE_DEADLINE, 30,
                "마감 임박 알림", "곧 마감됩니다.", dueAt, now.minusSeconds(1), now.minusSeconds(1)));

        notificationService.deliverDue();

        assertTrue(notificationRepository.findAll().stream()
                .filter(notification -> notification.getAssignmentId().toString().equals(assignmentId))
                .anyMatch(notification -> notification.getDeliveredAt() != null));
    }

    @Test
    void webPushSubscriptionUsesAuthenticatedOwnerAndValidatesEndpoint() throws Exception {
        String token = tokenFor("web-push@example.com", "10320");
        Security.addProvider(new BouncyCastleProvider());
        KeyPairGenerator generator = KeyPairGenerator.getInstance("ECDH", "BC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        String p256dh = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(nl.martijndwars.webpush.Utils.encode((ECPublicKey) generator.generateKeyPair().getPublic()));
        String auth = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]);
        mvc.perform(post("/notifications/push-subscriptions").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"endpoint":"https://push.example/subscription-1","p256dh":"%s","auth":"%s"}
                                """.formatted(p256dh, auth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        assertEquals(1, pushSubscriptionRepository.count());

        mvc.perform(post("/notifications/push-subscriptions").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"endpoint":"http://push.example/insecure","p256dh":"%s","auth":"%s"}
                                """.formatted(p256dh, auth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        String invalidPublicKey = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[65]);
        mvc.perform(post("/notifications/push-subscriptions").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"endpoint":"https://push.example/invalid-key","p256dh":"%s","auth":"%s"}
                                """.formatted(invalidPublicKey, auth)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
    }

    @Test
    void validationErrorsReturnHowmuchStyleDetailsForWebApp() throws Exception {
        mvc.perform(post("/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"테스트","email":"g@g..coom","studentNumber":"5555","password":"1234567890"}
                        """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.status").value(422))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.message").value("요청 값이 올바르지 않습니다."))
                .andExpect(jsonPath("$.error.details.email").exists())
                .andExpect(jsonPath("$.error.details.studentNumber").exists());
    }

    @Test
    void passwordResetChangesPasswordAndRejectsReusedToken() throws Exception {
        tokenFor("reset@example.com", "10321");
        mvc.perform(post("/auth/password-reset/request").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"reset@example.com\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<SimpleMailMessage> mails = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(2)).send(mails.capture());
        String resetToken = mailToken(mails.getAllValues().getLast());
        String body = "{\"token\":\"" + resetToken + "\",\"newPassword\":\"new-example-password\"}";
        mvc.perform(post("/auth/password-reset/confirm").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(post("/auth/password-reset/confirm").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_OR_EXPIRED_EMAIL_TOKEN"));
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"reset@example.com\",\"password\":\"example-password\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"reset@example.com\",\"password\":\"new-example-password\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/internal/metrics").header("X-Monitoring-Token", "test-monitoring-token"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("records_email_delivery_total")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("records_email_users_unverified")));
    }

    @Test
    void accountDeletionRequiresPasswordAndRemovesOwnedData() throws Exception {
        String token = tokenFor("delete-me@example.com", "10322");
        String assignment = mvc.perform(post("/assignments").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title":"함께 삭제할 과제","subject":"수학","dueAt":"2030-08-08T23:00:00+09:00"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String assignmentId = assignment.replaceFirst(".*\\\"id\\\":\\\"([^\\\"]+).*", "$1");

        mvc.perform(delete("/users/me").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"wrong-password\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("INVALID_PASSWORD"));
        assertTrue(userRepository.findByEmail("delete-me@example.com").isPresent());

        mvc.perform(delete("/users/me").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"example-password\"}"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        assertTrue(userRepository.findByEmail("delete-me@example.com").isEmpty());
        assertTrue(assignmentRepository.findById(java.util.UUID.fromString(assignmentId)).isEmpty());
        mvc.perform(get("/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
    }

    @Test
    void profileAndPasswordCanBeUpdated() throws Exception {
        String token = tokenFor("profile@example.com", "10323");

        mvc.perform(patch("/users/me").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"수정학생\",\"studentNumber\":\"20323\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("수정학생"))
                .andExpect(jsonPath("$.data.studentNumber").value("20323"));

        mvc.perform(patch("/users/me/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong-password\",\"newPassword\":\"new-example-password\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("INVALID_PASSWORD"));

        mvc.perform(patch("/users/me/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"example-password\",\"newPassword\":\"new-example-password\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"profile@example.com\",\"password\":\"example-password\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"profile@example.com\",\"password\":\"new-example-password\"}"))
                .andExpect(status().isOk());
    }

    private String tokenFor(String email, String studentNumber) throws Exception {
        mvc.perform(post("/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"테스트학생","email":"%s","studentNumber":"%s","password":"example-password"}
                """.formatted(email, studentNumber))).andExpect(status().isCreated());
        var user = userRepository.findByEmail(email).orElseThrow();
        user.verifyEmail(Instant.now());
        userRepository.saveAndFlush(user);
        String response = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"example-password"}
                """.formatted(email))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return response.replaceFirst(".*\\\"accessToken\\\":\\\"([^\\\"]+).*", "$1");
    }

    private static String mailToken(SimpleMailMessage message) {
        return message.getText().replaceFirst("(?s).*token=([A-Za-z0-9_-]+).*", "$1");
    }

    private static String mailVerificationCode(SimpleMailMessage message) {
        return message.getText().replaceFirst("(?s).*?([0-9]{5}).*", "$1");
    }
}
