package com.rallit.domain.match.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.rallit.domain.match.entity.MatchGame;
import com.rallit.domain.match.entity.MatchPlayerResult;
import com.rallit.domain.match.enums.MatchGameOutcome;
import com.rallit.domain.match.enums.MatchOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MatchResultJudgeTest {

	private static final long ME = 1;
	private static final long OTHER = 2;
	private static final long ABSENT = 3;

	@ParameterizedTest
	@CsvSource({
			"WIN, 1, 0, WIN, 4",
			"WIN LOSS WIN, 2, 1, WIN, 4",
			"WIN LOSS, 1, 1, DRAW, 2",
			"LOSS, 0, 1, LOSS, 1",
			"FORFEIT, 0, 1, FORFEIT, -3",
			"FORFEIT FORFEIT, 0, 2, FORFEIT, -3",
			"WIN WIN FORFEIT, 2, 1, WIN, 4",
			"WIN FORFEIT, 1, 1, DRAW, 2",
			"LOSS FORFEIT, 0, 2, LOSS, 1"})
	void addsUpTheGamesOfEachPlayer(String outcomes, int wins, int losses, MatchOutcome outcome, int points) {
		var games = Arrays.stream(outcomes.split(" ")).map(MatchGameOutcome::valueOf)
				.map(mine -> game(Map.of(ME, mine, OTHER,
						mine == MatchGameOutcome.WIN ? MatchGameOutcome.LOSS : MatchGameOutcome.WIN)))
				.toList();

		assertThat(judge(games, Set.of(), true).get(ME)).isEqualTo(new MatchPlayerResult(wins, losses, outcome, points));
	}

	@Test
	void addsUpDoublesGamesPerPlayerEvenWhenPartnersChange() {
		var games = List.of(
				game(Map.of(1L, MatchGameOutcome.WIN, 2L, MatchGameOutcome.WIN,
						3L, MatchGameOutcome.LOSS, 4L, MatchGameOutcome.LOSS)),
				game(Map.of(1L, MatchGameOutcome.WIN, 3L, MatchGameOutcome.WIN,
						2L, MatchGameOutcome.LOSS, 4L, MatchGameOutcome.LOSS)));

		assertThat(MatchResultJudge.judge(List.of(1L, 2L, 3L, 4L), games, Set.of(), true)).isEqualTo(Map.of(
				1L, new MatchPlayerResult(2, 0, MatchOutcome.WIN, 4),
				2L, new MatchPlayerResult(1, 1, MatchOutcome.DRAW, 2),
				3L, new MatchPlayerResult(1, 1, MatchOutcome.DRAW, 2),
				4L, new MatchPlayerResult(0, 2, MatchOutcome.LOSS, 1)));
	}

	@Test
	void judgesAPlayerWithoutGamesAsNoShowUnlessMarkedAsAttended() {
		var games = List.of(game(Map.of(ME, MatchGameOutcome.WIN, OTHER, MatchGameOutcome.LOSS)));

		assertThat(judge(games, Set.of(), true).get(ABSENT))
				.isEqualTo(new MatchPlayerResult(0, 0, MatchOutcome.NO_SHOW, -3));
		assertThat(judge(games, Set.of(ABSENT), true).get(ABSENT))
				.isEqualTo(new MatchPlayerResult(0, 0, MatchOutcome.ATTENDED, 1));
	}

	@Test
	void prefersTheGamesOverTheAttendanceMark() {
		var games = List.of(game(Map.of(ME, MatchGameOutcome.WIN, OTHER, MatchGameOutcome.FORFEIT)));

		assertThat(judge(games, Set.of(ME, OTHER), true)).containsAllEntriesOf(Map.of(
				ME, new MatchPlayerResult(1, 0, MatchOutcome.WIN, 4),
				OTHER, new MatchPlayerResult(0, 1, MatchOutcome.FORFEIT, -3)));
	}

	@Test
	void judgesNobodyWithoutGames() {
		assertThat(judge(List.of(), Set.of(ABSENT), true)).isEmpty();
		assertThat(judge(List.of(), Set.of(), false)).isEmpty();
	}

	@Test
	void givesNoPointsNorPenaltiesInAnUnrankedMatch() {
		var games = List.of(game(Map.of(ME, MatchGameOutcome.WIN, OTHER, MatchGameOutcome.FORFEIT)));

		assertThat(judge(games, Set.of(), false)).isEqualTo(Map.of(
				ME, new MatchPlayerResult(1, 0, MatchOutcome.WIN, null),
				OTHER, new MatchPlayerResult(0, 1, MatchOutcome.LOSS, null),
				ABSENT, new MatchPlayerResult(0, 0, null, null)));
	}

	private static Map<Long, MatchPlayerResult> judge(List<MatchGame> games, Set<Long> attended, boolean ranked) {
		return MatchResultJudge.judge(List.of(ME, OTHER, ABSENT), games, attended, ranked);
	}

	private static MatchGame game(Map<Long, MatchGameOutcome> players) {
		return new MatchGame(null, players, null, null, null);
	}
}
