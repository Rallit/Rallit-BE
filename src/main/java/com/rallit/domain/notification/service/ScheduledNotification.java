package com.rallit.domain.notification.service;

import java.util.Map;

import com.rallit.domain.notification.enums.NotificationType;

public interface ScheduledNotification {

	NotificationType type();

	Map<String, Long> findDueMatchIdsByDedupeKey();

	void send(Long matchId);
}
