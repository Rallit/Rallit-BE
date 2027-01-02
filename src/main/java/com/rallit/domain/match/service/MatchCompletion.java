package com.rallit.domain.match.service;

import java.time.Clock;
import java.util.List;

import com.rallit.domain.match.repository.MatchRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class MatchCompletion {

	private static final int TIMEOUT_SECONDS = 5;

	private final MatchRepository matches;
	private final Clock clock;

	public List<Long> findDueMatchIds() {
		return matches.findConfirmedIdsEndedBy(clock.instant());
	}

	@Transactional(timeout = TIMEOUT_SECONDS)
	public void complete(Long matchId) {
		matches.findByIdForUpdate(matchId).orElseThrow().completeIfEnded(clock.instant());
	}
}
