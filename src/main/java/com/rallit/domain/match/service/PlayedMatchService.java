package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchApplicationRepository.MatchApplicant;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.global.config.TimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PlayedMatchService {

	private static final int RECENT_MATCH_COUNT = 3;

	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final Clock clock;

	public List<Long> recentCompanionIds(Long userId) {
		List<Match> recentMatches = findRecent(userId, RECENT_MATCH_COUNT);
		if (recentMatches.isEmpty()) {
			return List.of();
		}
		Map<Long, List<Long>> participantIds = applications.findApplicantsByMatchIdsAndStatus(
				recentMatches.stream().map(Match::getId).toList(), MatchApplicationStatus.CONFIRMED).stream()
				.collect(Collectors.groupingBy(MatchApplicant::getMatchId,
						Collectors.mapping(MatchApplicant::getUserId, Collectors.toList())));
		return recentMatches.stream()
				.flatMap(match -> Stream.concat(Stream.of(match.getHost().getId()),
						participantIds.getOrDefault(match.getId(), List.of()).stream()))
				.filter(id -> !id.equals(userId))
				.distinct()
				.toList();
	}

	public Optional<LocalDate> latestMatchDate(Long userId) {
		return findRecent(userId, 1).stream().findFirst()
				.map(match -> LocalDate.ofInstant(match.getCourtSlot().getStartsAt(), TimeConfig.SERVICE_ZONE));
	}

	private List<Match> findRecent(Long userId, int count) {
		return matches.findPlayedMatches(userId, clock.instant(), Limit.of(count));
	}
}
