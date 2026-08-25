package com.vbstreaming.records.domain.notification.service;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.vbstreaming.records.domain.notification.entity.Notification;
import com.vbstreaming.records.domain.notification.entity.NotificationPushToken;
import com.vbstreaming.records.domain.notification.repository.NotificationPushTokenRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
@ConditionalOnBean(FirebaseMessaging.class)
public class FcmPushService {
    private final FirebaseMessaging messaging;
    private final NotificationPushTokenRepository tokens;

    public boolean send(Notification notification) {
        List<NotificationPushToken> recipients = tokens.findByUserId(notification.getUserId());
        if (recipients.isEmpty()) return true;

        boolean delivered = false;
        for (NotificationPushToken recipient : recipients) {
            try {
                messaging.send(message(notification, recipient.getToken()));
                delivered = true;
            } catch (FirebaseMessagingException exception) {
                if (isInvalidToken(exception)) tokens.delete(recipient);
                else log.warn("FCM notification delivery failed for user {}", notification.getUserId(), exception);
            }
        }
        return delivered || tokens.findByUserId(notification.getUserId()).isEmpty();
    }

    private static Message message(Notification notification, String token) {
        return Message.builder()
                .setToken(token)
                .putData("notificationId", notification.getId().toString())
                .putData("assignmentId", notification.getAssignmentId().toString())
                .putData("type", notification.getType().name())
                .putData("title", notification.getTitle())
                .putData("message", notification.getMessage())
                .putData("dueAt", notification.getDueAt().toString())
                .build();
    }

    private static boolean isInvalidToken(FirebaseMessagingException exception) {
        MessagingErrorCode code = exception.getMessagingErrorCode();
        return code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT;
    }
}
