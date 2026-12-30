package com.rallit.domain.match.dto.response;

import java.util.List;
import java.util.Set;

import com.rallit.domain.match.entity.MatchGame;
import com.rallit.domain.match.enums.MatchGameOutcome;
import io.swagger.v3.oas.annotations.media.Schema;

public record MatchGameResponse(Long gameId,
		@Schema(description = "수정하거나 삭제할 때 그대로 보내는 값. 누가 고칠 때마다 바뀝니다.") Long version,
		@Schema(description = "이긴 쪽 회원 ID") List<Long> winnerUserIds,
		@Schema(description = "진 쪽 회원 ID. 기권한 사람도 들어 있습니다.") List<Long> loserUserIds,
		@Schema(description = "`loserUserIds` 중 기권한 회원 ID") List<Long> forfeitUserIds,
		@Schema(types = {"integer", "null"}, example = "6") Integer winnerScore,
		@Schema(types = {"integer", "null"}, example = "4") Integer loserScore,
		@Schema(description = "마지막으로 저장한 회원 ID") Long lastModifiedByUserId) {

	private static final Set<MatchGameOutcome> WON = Set.of(MatchGameOutcome.WIN);
	private static final Set<MatchGameOutcome> LOST = Set.of(MatchGameOutcome.LOSS, MatchGameOutcome.FORFEIT);
	private static final Set<MatchGameOutcome> FORFEITED = Set.of(MatchGameOutcome.FORFEIT);

	public static MatchGameResponse from(MatchGame game) {
		return new MatchGameResponse(game.getId(), game.getVersion(), userIds(game, WON), userIds(game, LOST),
				userIds(game, FORFEITED), game.getWinnerScore(), game.getLoserScore(), game.getModifiedBy().getId());
	}

	private static List<Long> userIds(MatchGame game, Set<MatchGameOutcome> outcomes) {
		return game.getPlayers().entrySet().stream()
				.filter(player -> outcomes.contains(player.getValue()))
				.map(player -> player.getKey())
				.sorted()
				.toList();
	}
}
