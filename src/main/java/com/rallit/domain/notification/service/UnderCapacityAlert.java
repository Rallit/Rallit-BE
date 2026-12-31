package com.rallit.domain.notification.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.notification.repository.ScheduledNotificationRepository;
import com.rallit.domain.user.enums.Gender;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class UnderCapacityAlert implements ScheduledNotification {

	private static final Duration LEAD = Duration.ofHours(4);

	private final ScheduledNotificationRepository due;
	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final NotificationWriter writer;
	private final Clock clock;

	@Override
	public NotificationType type() {
		return NotificationType.MATCH_UNDER_CAPACITY;
	}

	@Override
	public Map<String, Long> findDueMatchIdsByDedupeKey() {
		Instant now = clock.instant();
		Map<String, Long> matchIds = new LinkedHashMap<>();
		due.findUnfilledMatches(MatchApplicationStatus.SEAT_OCCUPYING, now, now.plus(LEAD)).stream()
				.filter(match -> isDue(now, match.getOpenedAt(), match.getStartsAt()))
				.forEach(match -> matchIds.put(
						dedupeKey(match.getMatchId(), match.getHostId(), match.getStartsAt()), match.getMatchId()));
		return matchIds;
	}

	@Override
	@Transactional(timeout = TIMEOUT_SECONDS)
	public void send(Long matchId) {
		Match match = matches.findByIdForUpdate(matchId).orElseThrow();
		Instant startsAt = match.getCourtSlot().getStartsAt();
		if (match.getStatus() == MatchStatus.RECRUITING && isDue(clock.instant(), match.getCreatedAt(), startsAt)
				&& match.hasOpenSeat(occupiedCount(matchId, Gender.MALE), occupiedCount(matchId, Gender.FEMALE))) {
			writer.save(Notification.of(type(), match.getHost(), match, null, "인원이 아직 모이지 않았어요",
					MatchNotificationText.summary(match), dedupeKey(matchId, match.getHost().getId(), startsAt)),
					match.getRecruitmentDeadline());
		}
	}

	private static boolean isDue(Instant now, Instant openedAt, Instant startsAt) {
		Instant dueAt = startsAt.minus(LEAD);
		return !now.isBefore(dueAt) && now.isBefore(startsAt) && !openedAt.isAfter(dueAt);
	}

	private int occupiedCount(Long matchId, Gender gender) {
		return (int) applications.countByMatchIdAndApplicantGenderAndStatusIn(matchId, gender,
				MatchApplicationStatus.SEAT_OCCUPYING);
	}

	private String dedupeKey(Long matchId, Long hostId, Instant startsAt) {
		return Notification.dedupeKey(type().name(), matchId, hostId, startsAt);
	}
}
