package com.rallit.domain.notification.event;

import java.time.Instant;

public record NotificationSaved(Long notificationId, Instant pushUntil) {
}
