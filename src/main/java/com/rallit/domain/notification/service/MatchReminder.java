package com.rallit.domain.notification.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.enums.MatchReminderTiming;
import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.notification.repository.ScheduledNotificationRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.global.config.TimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class MatchReminder implements ScheduledNotification {

	private static final Set<MatchStatus> UPCOMING = Set.of(MatchStatus.RECRUITING, MatchStatus.CONFIRMED);

	private final ScheduledNotificationRepository due;
	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final NotificationWriter writer;
	private final Clock clock;

	@Override
	public NotificationType type() {
		return NotificationType.MATCH_REMINDER;
	}

	@Override
	public Map<String, Long> findDueMatchIdsByDedupeKey() {
		Instant now = clock.instant();
		Map<String, Long> matchIds = new LinkedHashMap<>();
		for (var participant : due.findUpcomingParticipants(UPCOMING, now, now.plus(MatchReminderTiming.LONGEST_LEAD))) {
			Long matchId = participant.getMatchId();
			Instant startsAt = participant.getStartsAt();
			MatchReminderTiming.at(now, startsAt)
					.filter(timing -> timing.covers(participant.getConfirmedAt(), startsAt))
					.ifPresent(timing -> {
						matchIds.put(dedupeKey(timing, matchId, participant.getHostId(), startsAt), matchId);
						matchIds.put(dedupeKey(timing, matchId, participant.getApplicantId(), startsAt), matchId);
					});
		}
		return matchIds;
	}

	@Override
	@Transactional(timeout = TIMEOUT_SECONDS)
	public void send(Long matchId) {
		Match match = matches.findByIdForUpdate(matchId).orElseThrow();
		if (!UPCOMING.contains(match.getStatus())) {
			return;
		}
		List<MatchApplication> confirmed = applications.findAllByMatchIdAndStatusInForUpdate(matchId,
				List.of(MatchApplicationStatus.CONFIRMED));
		Instant now = clock.instant();
		Instant startsAt = match.getCourtSlot().getStartsAt();
		MatchReminderTiming.at(now, startsAt).ifPresent(timing -> {
			List<MatchApplication> participants = confirmed.stream()
					.filter(application -> timing.covers(application.getPaymentConfirmedAt(), startsAt))
					.toList();
			if (!participants.isEmpty()) {
				remind(timing, match, match.getHost(), null, now);
				participants.forEach(application -> remind(timing, match, application.getApplicant(), application, now));
			}
		});
	}

	private void remind(MatchReminderTiming timing, Match match, User recipient, MatchApplication application,
			Instant now) {
		Instant startsAt = match.getCourtSlot().getStartsAt();
		writer.save(Notification.of(type(), recipient, match, application, MatchNotificationText.dayAndHour(startsAt, now),
				match.getCourtSlot().getCourt().getName(),
				dedupeKey(timing, match.getId(), recipient.getId(), startsAt)), pushUntil(startsAt, now));
	}

	private static Instant pushUntil(Instant startsAt, Instant now) {
		Instant midnight = LocalDate.ofInstant(now, TimeConfig.SERVICE_ZONE).plusDays(1)
				.atStartOfDay(TimeConfig.SERVICE_ZONE).toInstant();
		return midnight.isBefore(startsAt) ? midnight : startsAt;
	}

	private String dedupeKey(MatchReminderTiming timing, Long matchId, Long recipientId, Instant startsAt) {
		return Notification.dedupeKey(type() + ":" + timing, matchId, recipientId, startsAt);
	}
}
