package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchApplicationExpireReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class MatchFinalDeadlineFollowUp {

	private static final int TIMEOUT_SECONDS = 5;

	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	public List<Long> findDueMatchIds() {
		return matches.findRecruitingIdsPastFinalDeadline(now());
	}

	@Transactional(timeout = TIMEOUT_SECONDS)
	public void process(Long matchId) {
		Match match = matches.findByIdForUpdate(matchId).orElseThrow();
		Instant now = now();
		if (match.getStatus() != MatchStatus.RECRUITING
				|| now.isBefore(MatchApplicationEligibility.finalDeadline(match))) {
			return;
		}
		List<MatchApplication> activeApplications = applications.findAllByMatchIdAndStatusInForUpdate(matchId,
				MatchApplicationStatus.ACTIVE);
		activeApplications.forEach(application -> application.expireIfOverdue(now).ifPresent(
				reason -> events.publishEvent(new MatchEvent.ApplicationExpired(application.getId(), reason))));
		int occupiedCount = (int) activeApplications.stream()
				.filter(application -> MatchApplicationStatus.SEAT_OCCUPYING.contains(application.getStatus()))
				.count();
		if (occupiedCount == 0) {
			cancel(match, activeApplications, now);
		} else {
			confirm(match, occupiedCount, activeApplications, now);
		}
	}

	private void confirm(Match match, int occupiedCount, List<MatchApplication> activeApplications, Instant now) {
		match.confirmAtFinalDeadline(occupiedCount, now);
		activeApplications.stream()
				.filter(application -> MatchApplicationStatus.SEAT_WAITING.contains(application.getStatus()))
				.forEach(application -> {
					application.expire(now);
					events.publishEvent(new MatchEvent.ApplicationExpired(application.getId(),
							MatchApplicationExpireReason.CONFIRMED_AT_FINAL_DEADLINE));
				});
		events.publishEvent(new MatchEvent.MatchConfirmedAtFinalDeadline(match.getId()));
	}

	private void cancel(Match match, List<MatchApplication> activeApplications, Instant now) {
		match.cancelAtFinalDeadline(now);
		activeApplications.stream()
				.filter(application -> MatchApplicationStatus.ACTIVE.contains(application.getStatus()))
				.forEach(application -> application.cancel(MatchApplicationCancelReason.MATCH_CANCELED, now));
		events.publishEvent(new MatchEvent.MatchCanceledAtFinalDeadline(match.getId()));
	}

	private Instant now() {
		return clock.instant().truncatedTo(ChronoUnit.MICROS);
	}
}
