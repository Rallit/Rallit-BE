package com.rallit.domain.notification.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.repository.MatchGameRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.service.MatchParticipants;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.notification.repository.ScheduledNotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class MatchResultReminder implements ScheduledNotification {

	private static final Duration LEAD = Duration.ofHours(24);

	private final ScheduledNotificationRepository due;
	private final MatchRepository matches;
	private final MatchParticipants participants;
	private final MatchGameRepository games;
	private final NotificationWriter writer;
	private final Clock clock;

	@Override
	public NotificationType type() {
		return NotificationType.MATCH_RESULT_REMINDER;
	}

	@Override
	public Map<String, Long> findDueMatchIdsByDedupeKey() {
		Instant confirmedNow = clock.instant().minus(Match.RESULT_CONFIRM_PERIOD);
		Map<String, Long> matchIds = new LinkedHashMap<>();
		due.findUnrecordedMatches(confirmedNow, confirmedNow.plus(LEAD)).forEach(match -> matchIds.put(
				dedupeKey(match.getMatchId(), match.getHostId(), match.getStartsAt()), match.getMatchId()));
		return matchIds;
	}

	@Override
	@Transactional(timeout = TIMEOUT_SECONDS)
	public void send(Long matchId) {
		Match match = matches.findByIdForUpdate(matchId).orElseThrow();
		if (!match.isResultInputOpen(clock.instant()) || games.existsByMatchId(matchId)) {
			return;
		}
		Instant confirmAt = match.resultConfirmAt();
		String title = MatchNotificationText.dateAndHour(confirmAt) + "까지 경기 결과를 입력해 주세요";
		String body = MatchNotificationText.summary(match) + (match.isRanked() ? " · 입력하지 않으면 포인트가 없어요" : "");
		participants.findAll(match).forEach(recipient -> writer.save(Notification.of(type(), recipient, match, null,
				title, body, dedupeKey(matchId, recipient.getId(), match.getCourtSlot().getStartsAt())), confirmAt));
	}

	private String dedupeKey(Long matchId, Long recipientId, Instant startsAt) {
		return Notification.dedupeKey(type().name(), matchId, recipientId, startsAt);
	}
}
