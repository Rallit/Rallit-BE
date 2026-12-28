package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class MatchApplicationExpiry {

	private static final int TIMEOUT_SECONDS = 5;

	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	public List<Long> findOverdueMatchIds() {
		return applications.findOverdue(now()).stream()
				.map(MatchApplicationRepository.OverdueApplication::getMatchId)
				.distinct()
				.toList();
	}

	@Transactional(timeout = TIMEOUT_SECONDS)
	public void expire(Long matchId) {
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
