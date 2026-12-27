package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.notification.service.ScheduledNotification;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class MatchApplicationExpiry implements ScheduledNotification {

	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	@Override
	public NotificationType type() {
		return NotificationType.APPLICATION_EXPIRED;
	}

	@Override
	public Map<String, Long> findDueMatchIdsByDedupeKey() {
		Map<String, Long> matchIds = new LinkedHashMap<>();
		applications.findOverdue(now()).forEach(application -> matchIds.put(
				Notification.dedupeKey(type(), application.getApplicationId()), application.getMatchId()));
		return matchIds;
	}

	@Override
	@Transactional(timeout = TIMEOUT_SECONDS)
	public void send(Long matchId) {
		matches.findByIdForUpdate(matchId).orElseThrow();
		Instant now = now();
		applications.findAllByMatchIdAndStatusInForUpdate(matchId, MatchApplicationStatus.UNCONFIRMED)
				.forEach(application -> application.overdueReason(now).ifPresent(reason -> {
					application.expire(now);
					events.publishEvent(new MatchEvent.ApplicationExpired(application.getId(), reason));
				}));
	}

	private Instant now() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}
}
