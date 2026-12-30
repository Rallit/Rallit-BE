package com.rallit.domain.ranking.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.util.List;

import com.rallit.domain.ranking.enums.RankingSort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RankingTest {

	private static final Instant CONFIRMED_AT = Instant.parse("2027-01-05T00:00:00Z");

	@Test
	void givesTheSameRankToTheSamePointsAndSkipsTheNextRanks() {
		Ranking ranking = ranking(score(1, -3), score(2, 9), score(3, 7), score(4, 9), score(5, 7));

		assertThat(ranking.players()).extracting(RankedPlayer::userId, RankedPlayer::rank)
				.containsExactly(tuple(2L, 1), tuple(4L, 1), tuple(3L, 3), tuple(5L, 3), tuple(1L, 5));
	}

	@Test
	void putsTheEarlierLastConfirmationFirstWithinTheSameRank() {
		Ranking ranking = ranking(score(1, 4, 1, 2), score(3, 4, 1, 1), score(2, 4, 2, 1));

		assertThat(ranking.players()).extracting(RankedPlayer::userId).containsExactly(2L, 3L, 1L);
		assertThat(ranking.players()).extracting(RankedPlayer::rank).containsOnly(1);
	}

	@Test
	void ranksByMatchCountAndPutsTheHigherPointsFirstWithinTheSameRank() {
		Ranking ranking = new Ranking(List.of(score(1, 9, 3, 0), score(2, 3, 5, 0), score(3, 12, 3, 1),
				score(4, -3, 0, 0)), RankingSort.MATCHES);

		assertThat(ranking.players()).extracting(RankedPlayer::userId, RankedPlayer::rank)
				.containsExactly(tuple(2L, 1), tuple(3L, 2), tuple(1L, 2), tuple(4L, 4));
	}

	@ParameterizedTest
	@CsvSource(nullValues = "null", value = {"1, null", "2, null", "3, 2", "4, 2", "5, 10", "6, 3"})
	void countsThePointsToTheNextHigherScore(long userId, Long points) {
		Ranking ranking = ranking(score(1, 9), score(2, 9), score(3, 7), score(4, 7), score(5, -3), score(6, -6));

		assertThat(ranking.pointsToNextRank(ranking.find(userId).orElseThrow())).isEqualTo(points);
	}

	@ParameterizedTest
	@CsvSource({"1, 1 2", "2, 1 2 3", "3, 2 3 4", "4, 3 4", "5, ''"})
	void findsThePlayersNextToMe(long userId, String near) {
		Ranking ranking = ranking(score(1, 9), score(2, 7), score(3, 7), score(4, 1));

		assertThat(ranking.near(userId)).extracting(player -> player.userId().toString())
				.isEqualTo(near.isEmpty() ? List.of() : List.of(near.split(" ")));
	}

	@Test
	void findsOnlyMeWhenNobodyElseIsRanked() {
		assertThat(ranking(score(1, 9)).near(1L)).extracting(RankedPlayer::userId).containsExactly(1L);
	}

	@Test
	void comparesWithTheEarlierRanking() {
		Ranking earlier = ranking(score(1, 5), score(2, 4), score(3, 0));
		Ranking later = ranking(score(1, 5), score(2, 8), score(3, 0), score(4, 4));

		assertThat(later.players()).extracting(RankedPlayer::userId, earlier::changeTo)
				.containsExactly(tuple(2L, 1), tuple(1L, -1), tuple(4L, null), tuple(3L, -1));
	}

	@ParameterizedTest
	@CsvSource(nullValues = "null", value = {"2, 1, 67", "1, 2, 33", "1, 1, 50", "1, 7, 13", "3, 0, 100", "0, 3, 0",
			"0, 0, null"})
	void roundsTheWinRateWithoutDraws(long wins, long losses, Integer winRate) {
		assertThat(new PlayerScore(1L, 0, wins, 3, losses, wins + losses + 3, CONFIRMED_AT).winRate())
				.isEqualTo(winRate);
	}

	private static Ranking ranking(PlayerScore... scores) {
		return new Ranking(List.of(scores), RankingSort.POINTS);
	}

	private static PlayerScore score(long userId, long points) {
		return score(userId, points, 1, 0);
	}

	private static PlayerScore score(long userId, long points, long matchCount, long confirmedAfterSeconds) {
		return new PlayerScore(userId, points, 0, 0, 0, matchCount, CONFIRMED_AT.plusSeconds(confirmedAfterSeconds));
	}
}
