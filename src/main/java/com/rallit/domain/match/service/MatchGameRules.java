package com.rallit.domain.match.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.rallit.domain.match.dto.request.MatchGameRequest;
import com.rallit.domain.match.enums.MatchGameOutcome;
import com.rallit.domain.match.exception.MatchResultErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;

final class MatchGameRules {

	private MatchGameRules() {
	}

	static Map<Long, MatchGameOutcome> players(MatchGameRequest request, Set<Long> participantIds) {
		Set<Long> losers = new HashSet<>(request.loserUserIds());
		losers.addAll(request.forfeitUserIds());
		Set<Long> winners = request.winnerUserIds().isEmpty() && !request.forfeitUserIds().isEmpty()
				? onlyOpponent(losers, participantIds) : request.winnerUserIds();
		if (!participantIds.containsAll(winners) || !participantIds.containsAll(losers)) {
			throw new GeneralException(MatchResultErrorStatus.PLAYER_NOT_IN_MATCH);
		}
		if (winners.isEmpty()) {
			throw new GeneralException(MatchResultErrorStatus.GAME_WINNER_REQUIRED);
		}
		if (losers.isEmpty()) {
			throw new GeneralException(MatchResultErrorStatus.GAME_LOSER_REQUIRED);
		}
		if (winners.stream().anyMatch(losers::contains)) {
			throw new GeneralException(MatchResultErrorStatus.GAME_SIDE_CONFLICT);
		}
		Map<Long, MatchGameOutcome> players = new HashMap<>();
		winners.forEach(userId -> players.put(userId, MatchGameOutcome.WIN));
		losers.forEach(userId -> players.put(userId, MatchGameOutcome.LOSS));
		request.forfeitUserIds().forEach(userId -> players.put(userId, MatchGameOutcome.FORFEIT));
		return players;
	}

	private static Set<Long> onlyOpponent(Set<Long> losers, Set<Long> participantIds) {
		if (participantIds.size() != 2) {
			return Set.of();
		}
		Set<Long> opponents = new HashSet<>(participantIds);
		opponents.removeAll(losers);
		return opponents;
	}
}
