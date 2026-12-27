package com.rallit.domain.notification.service;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.rallit.domain.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledNotificationJob {

	private final List<ScheduledNotification> scheduled;
	private final NotificationRepository notifications;

	@Scheduled(cron = "0 * * * * *")
	public void run() {
		scheduled.forEach(this::sendDue);
	}

	private void sendDue(ScheduledNotification notification) {
		try {
			findUnsentMatchIds(notification).forEach(matchId -> send(notification, matchId));
		} catch (RuntimeException failure) {
			log.error("Scheduled notification lookup failed: type={}", notification.type(), failure);
		}
	}

	private Set<Long> findUnsentMatchIds(ScheduledNotification notification) {
		var matchIds = new LinkedHashMap<>(notification.findDueMatchIdsByDedupeKey());
		if (!matchIds.isEmpty()) {
			matchIds.keySet().removeAll(notifications.findSavedDedupeKeys(matchIds.keySet().toArray(String[]::new)));
		}
		return new LinkedHashSet<>(matchIds.values());
	}

	private static void send(ScheduledNotification notification, Long matchId) {
		try {
			notification.send(matchId);
		} catch (RuntimeException failure) {
			log.error("Scheduled notification failed: type={}, matchId={}", notification.type(), matchId, failure);
		}
	}
}
