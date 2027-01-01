package com.rallit.domain.match.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.rallit.domain.match.dto.response.FinishedMatchResponse;
import com.rallit.domain.match.dto.response.HeadToHeadResponse;
import com.rallit.domain.match.dto.response.PastMatchResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.PastMatchFilter;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchApplicationRepository.MatchApplicant;
import com.rallit.domain.match.repository.MatchApplicationRepository.MatchApplicationCount;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.repository.MatchResultRepository;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.config.TimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PlayedMatchService {

	private static final int RECENT_MATCH_COUNT = 3;

	private static final Comparator<Match> LATEST_FIRST = Comparator
			.comparing((Match match) -> match.getCourtSlot().getStartsAt())
			.thenComparing(Match::getId)
			.reversed();

	private final MatchRepository matches;
	private final MatchApplicationRepository applications;
	private final MatchResultRepository results;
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

	public PageResponse<FinishedMatchResponse> finished(Long userId, int page, int size) {
		Instant now = clock.instant();
		Page<Match> finished = matches.findFinishedMatches(userId, now.minus(Match.RESULT_CONFIRM_PERIOD), now,
				PageRequest.of(page, size));
		MatchPageRange.requireInRange(finished);
		Map<Long, Long> occupiedSeats = occupiedSeats(finished.stream().map(Match::getId).toList());
		return PageResponse.from(finished.map(match -> FinishedMatchResponse.from(match,
				occupiedSeats.getOrDefault(match.getId(), 0L))));
	}

	public PageResponse<PastMatchResponse> past(Long userId, PastMatchFilter filter, int page, int size) {
		Page<Match> past = matches.findPastMatches(userId, filter != PastMatchFilter.CANCELED,
				filter != PastMatchFilter.COMPLETED, filter == PastMatchFilter.HOSTED,
				clock.instant().minus(Match.RESULT_CONFIRM_PERIOD), MatchApplicationStatus.ACTIVE,
				PageRequest.of(page, size));
		MatchPageRange.requireInRange(past);
		List<Long> matchIds = past.stream().map(Match::getId).toList();
		Map<Long, Long> occupiedSeats = occupiedSeats(matchIds);
		Map<Long, MatchApplication> participations = pastParticipations(userId, matchIds);
		return PageResponse.from(past.map(match -> PastMatchResponse.of(match, participations.get(match.getId()),
				occupiedSeats.getOrDefault(match.getId(), 0L))));
	}

	public Optional<LocalDate> latestMatchDate(Long userId) {
		return findRecent(userId, 1).stream().findFirst()
				.map(match -> LocalDate.ofInstant(match.getCourtSlot().getStartsAt(), TimeConfig.SERVICE_ZONE));
	}

	public Optional<HeadToHeadResponse> headToHead(Long userId, Long rivalId) {
		return Optional.of(results.findGameDifferences(userId, rivalId))
				.filter(differences -> !differences.isEmpty())
				.map(HeadToHeadResponse::from);
	}

	private Map<Long, MatchApplication> pastParticipations(Long userId, List<Long> matchIds) {
		if (matchIds.isEmpty()) {
			return Map.of();
		}
		return applications.findPastParticipations(matchIds, userId).stream()
				.collect(Collectors.toMap(application -> application.getMatch().getId(), Function.identity(),
						(earlier, later) -> earlier.getStatus() == MatchApplicationStatus.CONFIRMED ? earlier : later));
	}

	private Map<Long, Long> occupiedSeats(List<Long> matchIds) {
		if (matchIds.isEmpty()) {
			return Map.of();
		}
		return applications.countByMatchIdsAndStatuses(matchIds, List.of(MatchApplicationStatus.CONFIRMED)).stream()
				.collect(Collectors.toMap(MatchApplicationCount::getMatchId, MatchApplicationCount::getCount));
	}

	private List<Match> findRecent(Long userId, int count) {
		Instant now = clock.instant();
		Limit limit = Limit.of(count);
		return Stream.concat(matches.findPlayedMatchesByHostId(userId, now, limit).stream(),
				matches.findPlayedMatchesByApplicantId(userId, now, limit).stream())
				.sorted(LATEST_FIRST)
				.limit(count)
				.toList();
	}
}
