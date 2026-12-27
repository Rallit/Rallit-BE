package com.rallit.domain.notification.service;

import java.time.Instant;

import com.rallit.domain.notification.client.WebPushClient;
import com.rallit.domain.notification.dto.PushMessage;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.entity.PushSubscription;
import com.rallit.domain.notification.event.NotificationSaved;
import com.rallit.domain.notification.repository.NotificationRepository;
import com.rallit.domain.notification.repository.PushSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class PushNotificationListener {

	private final NotificationRepository notifications;
	private final PushSubscriptionRepository subscriptions;
	private final WebPushClient client;
	private final ObjectMapper json;
	private final TaskExecutor applicationTaskExecutor;

	@Async
	@TransactionalEventListener
	public void on(NotificationSaved event) {
		if (client.isEnabled()) {
			notifications.findById(event.notificationId()).ifPresent(
					notification -> send(notification, event.pushUntil()));
		}
	}

	private void send(Notification notification, Instant pushUntil) {
		Long recipientId = notification.getRecipient().getId();
		byte[] payload = json.writeValueAsBytes(PushMessage.from(notification));
		subscriptions.findAllByUserIdOrderById(recipientId).forEach(subscription ->
				applicationTaskExecutor.execute(() -> send(subscription, recipientId, payload, pushUntil)));
	}

	private void send(PushSubscription subscription, Long recipientId, byte[] payload, Instant pushUntil) {
		var result = client.send(subscription, payload, pushUntil,
				() -> subscriptions.existsByIdAndUserId(subscription.getId(), recipientId));
		if (result == WebPushClient.Result.EXPIRED) {
			subscriptions.deleteByIdAndUserId(subscription.getId(), recipientId);
		}
	}
}
