package com.rallit.domain.ranking;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchPlayerResult;
import com.rallit.domain.match.entity.MatchResult;
import com.rallit.domain.match.enums.MatchOutcome;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.support.EntityFixtures;
import jakarta.persistence.EntityManager;

public final class RankingFixtures {

	private static final Duration FROM_START_TO_CONFIRMATION = Duration.ofHours(2 + 72);

	private RankingFixtures() {
	}

	public static User member(EntityManager entityManager) {
		User user = EntityFixtures.user(entityManager, "랭킹" + UUID.randomUUID().toString().substring(0, 8), Gender.MALE);
		entityManager.persist(user);
		return user;
	}

	public static Match rankedMatch(EntityManager entityManager, Court court, User host, Instant confirmedAt) {
		return match(entityManager, court, host, confirmedAt, true);
	}

	public static Match unrankedMatch(EntityManager entityManager, Court court, User host, Instant confirmedAt) {
		return match(entityManager, court, host, confirmedAt, false);
	}

	private static Match match(EntityManager entityManager, Court court, User host, Instant confirmedAt,
			boolean ranked) {
		Instant startsAt = confirmedAt.minus(FROM_START_TO_CONFIRMATION);
		var slot = EntityFixtures.courtSlot(court, host, UUID.randomUUID().toString().substring(0, 8), startsAt);
		entityManager.persist(slot);
		var match = Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.DOUBLES))
				.maleRecruitCount(4).femaleRecruitCount(1).participationFee(10000).ranked(ranked)
				.recruitmentDeadline(startsAt.minus(Duration.ofHours(1))).build();
		entityManager.persist(match);
		return match;
	}

	public static MatchResult result(EntityManager entityManager, Match match, Map<User, MatchOutcome> outcomes) {
		Map<Long, MatchPlayerResult> players = new HashMap<>();
		outcomes.forEach((user, outcome) -> players.put(user.getId(), player(outcome, match.isRanked())));
		var result = new MatchResult(match, players);
		entityManager.persist(result);
		return result;
	}

	private static MatchPlayerResult player(MatchOutcome outcome, boolean ranked) {
		Integer points = ranked ? outcome.getPoints() : null;
		return switch (outcome) {
			case WIN -> new MatchPlayerResult(2, 1, outcome, points);
			case DRAW -> new MatchPlayerResult(1, 1, outcome, points);
			case LOSS -> new MatchPlayerResult(1, 2, outcome, points);
			case FORFEIT -> new MatchPlayerResult(0, 2, outcome, points);
			case ATTENDED, NO_SHOW -> new MatchPlayerResult(0, 0, outcome, points);
		};
	}
}
