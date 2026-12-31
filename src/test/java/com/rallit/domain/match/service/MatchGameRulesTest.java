package com.rallit.domain.match.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.rallit.domain.match.dto.request.MatchGameRequest;
import com.rallit.domain.match.enums.MatchGameOutcome;
import com.rallit.global.apiPayload.exception.GeneralException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MatchGameRulesTest {

	private static final Set<Long> TWO = Set.of(1L, 2L);
	private static final Set<Long> FOUR = Set.of(1L, 2L, 3L, 4L);

	@Test
	void countsAForfeitOnTheLosingSideWhetherOrNotItIsAlsoSentAsALoser() {
		var expected = Map.of(1L, MatchGameOutcome.WIN, 2L, MatchGameOutcome.LOSS, 3L, MatchGameOutcome.FORFEIT);

		assertThat(MatchGameRules.players(request("1", "2", "3"), FOUR)).isEqualTo(expected);
		assertThat(MatchGameRules.players(request("1", "2 3", "3"), FOUR)).isEqualTo(expected);
	}

	@Test
	void letsTheOpponentWinWhenOnlyTheForfeitIsSentInAMatchOfTwo() {
		var expected = Map.of(1L, MatchGameOutcome.WIN, 2L, MatchGameOutcome.FORFEIT);

		assertThat(MatchGameRules.players(request("", "", "2"), TWO)).isEqualTo(expected);
		assertThat(MatchGameRules.players(request("", "2", "2"), TWO)).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({
			"'', '', '', GAME_WINNER_REQUIRED",
			"'', 2, '', GAME_WINNER_REQUIRED",
			"'', '', 2, GAME_WINNER_REQUIRED",
			"1, '', '', GAME_LOSER_REQUIRED",
			"1, '1 2', '', GAME_SIDE_CONFLICT",
			"1, 2, 1, GAME_SIDE_CONFLICT",
			"9, 2, '', PLAYER_NOT_IN_MATCH",
			"1, 9, '', PLAYER_NOT_IN_MATCH",
			"1, 2, 9, PLAYER_NOT_IN_MATCH"})
	void rejectsAnInvalidGame(String winners, String losers, String forfeits, String code) {
		assertRejected(request(winners, losers, forfeits), FOUR, code);
	}

	@ParameterizedTest
	@CsvSource({"'', 2, '', GAME_WINNER_REQUIRED", "'', '', '1 2', GAME_WINNER_REQUIRED",
			"'', '', 9, PLAYER_NOT_IN_MATCH"})
	void letsTheOpponentWinOnlyForASingleForfeit(String winners, String losers, String forfeits, String code) {
		assertRejected(request(winners, losers, forfeits), TWO, code);
	}

	private static void assertRejected(MatchGameRequest request, Set<Long> participants, String code) {
		assertThatThrownBy(() -> MatchGameRules.players(request, participants))
				.isInstanceOfSatisfying(GeneralException.class,
						failure -> assertThat(failure.getErrorReason().getCode()).isEqualTo(code));
	}

	private static MatchGameRequest request(String winners, String losers, String forfeits) {
		return new MatchGameRequest(ids(winners), ids(losers), ids(forfeits), null, null);
	}

	private static Set<Long> ids(String value) {
		return Arrays.stream(value.split(" ")).filter(id -> !id.isEmpty()).map(Long::valueOf)
				.collect(Collectors.toSet());
	}
}
