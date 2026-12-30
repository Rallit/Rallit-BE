package com.rallit.domain.ranking.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.rallit.domain.ranking.dto.MyRankingResponse;
import com.rallit.domain.ranking.dto.PreviousRankingResponse;
import com.rallit.domain.ranking.dto.RankingPlayerResponse;
import com.rallit.domain.ranking.dto.RankingResponse;
import com.rallit.domain.ranking.enums.RankingPeriod;
import com.rallit.domain.ranking.enums.RankingSort;
import com.rallit.domain.ranking.model.RankedPlayer;
import com.rallit.domain.ranking.model.Ranking;
import com.rallit.domain.ranking.model.RankingDates;
import com.rallit.domain.ranking.repository.RankingRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.config.TimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class RankingService {

	private final RankingRepository rankings;
	private final UserRepository users;
	private final Clock clock;

	public RankingResponse list(Long userId, RankingPeriod period, RankingSort sort, int page, int size) {
		LocalDate today = today();
		RankingDates dates = period.containing(today);
		Ranking ranking = ranking(dates.startsAt(), dates.endsAt(), sort);
		Ranking atMidnight = ranking(dates.startsAt(), RankingDates.startOf(today), sort);

		PageRequest pageable = PageRequest.of(page, size);
		List<RankedPlayer> shown = ranking.players().stream().skip(pageable.getOffset()).limit(size).toList();
		List<RankedPlayer> near = ranking.near(userId);
		Map<Long, User> profiles = users.findAllById(
						Stream.concat(shown.stream(), near.stream()).map(RankedPlayer::userId).distinct().toList())
				.stream().collect(Collectors.toMap(User::getId, Function.identity()));
		Function<RankedPlayer, RankingPlayerResponse> response = player -> RankingPlayerResponse.of(player,
				atMidnight.changeTo(player), profiles.get(player.userId()));

		return new RankingResponse(dates.startDate(), dates.endDate(), dates.remainingDays(today),
				PageResponse.from(new PageImpl<>(shown.stream().map(response).toList(), pageable,
						ranking.players().size())),
				near.stream().map(response).toList());
	}

	public MyRankingResponse mine(Long userId, RankingPeriod period) {
		LocalDate today = today();
		RankingDates dates = period.containing(today);
		Ranking ranking = ranking(dates.startsAt(), dates.endsAt(), RankingSort.POINTS);
		Ranking atMidnight = ranking(dates.startsAt(), RankingDates.startOf(today), RankingSort.POINTS);
		return ranking.find(userId)
				.map(me -> MyRankingResponse.of(me, atMidnight.changeTo(me), ranking.pointsToNextRank(me)))
				.orElseGet(MyRankingResponse::unranked);
	}

	public PreviousRankingResponse previous(Long userId, RankingPeriod period) {
		RankingDates dates = period.before(today());
		Ranking ranking = ranking(dates.startsAt(), dates.endsAt(), RankingSort.POINTS);
		return new PreviousRankingResponse(dates.startDate(), dates.endDate(),
				ranking.players().stream().findFirst().map(this::winner).orElse(null),
				ranking.find(userId)
						.map(me -> new PreviousRankingResponse.Mine(me.rank(), me.score().points())).orElse(null));
	}

	private PreviousRankingResponse.Winner winner(RankedPlayer first) {
		return new PreviousRankingResponse.Winner(first.userId(),
				users.findById(first.userId()).orElseThrow().getNickname(), first.score().points());
	}

	private Ranking ranking(Instant from, Instant until, RankingSort sort) {
		return new Ranking(rankings.sumScores(from, until), sort);
	}

	private LocalDate today() {
		return LocalDate.ofInstant(clock.instant(), TimeConfig.SERVICE_ZONE);
	}
}
