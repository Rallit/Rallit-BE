package com.rallit.domain.notification.service;

import com.rallit.domain.notification.client.WebPushClient;
import com.rallit.domain.notification.dto.PushMessage;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.event.NotificationSaved;
import com.rallit.domain.notification.repository.NotificationRepository;
import com.rallit.domain.notification.repository.PushSubscriptionRepository;
import lombok.RequiredArgsConstructor;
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

	@Async
	@TransactionalEventListener
	public void on(NotificationSaved event) {
		if (client.isEnabled()) {
			notifications.findByDedupeKey(event.dedupeKey()).ifPresent(this::send);
		}
	}

	private void send(Notification notification) {
		Long recipientId = notification.getRecipient().getId();
		byte[] payload = json.writeValueAsBytes(PushMessage.from(notification));
		for (var subscription : subscriptions.findAllByUserIdOrderById(recipientId)) {
			if (client.send(subscription, payload) == WebPushClient.Result.EXPIRED) {
				subscriptions.deleteByIdAndUserId(subscription.getId(), recipientId);
			}
		}
	}
}
