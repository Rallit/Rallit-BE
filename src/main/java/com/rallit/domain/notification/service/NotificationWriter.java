package com.rallit.domain.notification.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.event.NotificationSaved;
import com.rallit.domain.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class NotificationWriter {

	private final NotificationRepository notifications;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	public void save(Notification notification) {
		save(notification, null);
	}

	public void save(Notification notification, Instant pushUntil) {
		if (notifications.saveIfAbsent(notification, clock.instant().truncatedTo(ChronoUnit.MICROS)) == 1) {
			events.publishEvent(new NotificationSaved(
					notifications.findIdByDedupeKey(notification.getDedupeKey()), pushUntil));
		}
	}
}
