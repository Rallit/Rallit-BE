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

	public static Match match(EntityManager entityManager, Court court, User host, Instant confirmedAt,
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
		outcomes.forEach((user, outcome) -> players.put(user.getId(),
				new MatchPlayerResult(2, 1, outcome, match.isRanked() ? outcome.getPoints() : null)));
		var result = new MatchResult(match, players);
		entityManager.persist(result);
		return result;
	}
}
