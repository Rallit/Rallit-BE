package com.rallit.domain.match.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.rallit.domain.match.entity.MatchGame;
import com.rallit.domain.match.entity.MatchPlayerResult;
import com.rallit.domain.match.enums.MatchGameOutcome;
import com.rallit.domain.match.enums.MatchOutcome;

final class MatchResultJudge {

	private MatchResultJudge() {
	}

	static Map<Long, MatchPlayerResult> judge(Collection<Long> participantIds, List<MatchGame> games,
			Set<Long> attendedUserIds, boolean ranked) {
		if (games.isEmpty()) {
			return Map.of();
		}
		return participantIds.stream().collect(Collectors.toMap(userId -> userId, userId -> {
			List<MatchGameOutcome> played = games.stream()
					.map(game -> game.getPlayers().get(userId))
					.filter(Objects::nonNull)
					.toList();
			return ranked ? rankedResult(played, attendedUserIds.contains(userId)) : unrankedResult(played);
		}));
	}

	private static MatchPlayerResult rankedResult(List<MatchGameOutcome> played, boolean attended) {
		MatchOutcome outcome;
		if (played.isEmpty()) {
			outcome = attended ? MatchOutcome.ATTENDED : MatchOutcome.NO_SHOW;
		} else if (played.stream().allMatch(MatchGameOutcome.FORFEIT::equals)) {
			outcome = MatchOutcome.FORFEIT;
		} else {
			outcome = compare(played);
		}
		return new MatchPlayerResult(wins(played), losses(played), outcome, outcome.getPoints());
	}

	private static MatchPlayerResult unrankedResult(List<MatchGameOutcome> played) {
		return played.isEmpty() ? MatchPlayerResult.notRecorded(false)
				: new MatchPlayerResult(wins(played), losses(played), compare(played), null);
	}

	private static MatchOutcome compare(List<MatchGameOutcome> played) {
		int difference = wins(played) - losses(played);
		if (difference == 0) {
			return MatchOutcome.DRAW;
		}
		return difference > 0 ? MatchOutcome.WIN : MatchOutcome.LOSS;
	}

	private static int wins(List<MatchGameOutcome> played) {
		return (int) played.stream().filter(MatchGameOutcome.WIN::equals).count();
	}

	private static int losses(List<MatchGameOutcome> played) {
		return played.size() - wins(played);
	}
}
