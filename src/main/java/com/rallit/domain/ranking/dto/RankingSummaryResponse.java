package com.rallit.domain.ranking.dto;

import com.rallit.domain.ranking.model.PlayerScore;
import com.rallit.domain.ranking.model.RankedPlayer;
import io.swagger.v3.oas.annotations.media.Schema;

public record RankingSummaryResponse(
		@Schema(description = "포인트순 순위. 이 기간에 확정된 랭킹 매치가 없으면 null입니다.",
				types = {"integer", "null"}, example = "12") Integer rank,
		@Schema(description = RankingPlayerResponse.RANK_CHANGE_DESCRIPTION, types = {"integer", "null"}, example = "3")
		Integer rankChange,
		@Schema(description = "이 기간에 받은 랭킹 포인트의 합. 음수일 수 있습니다.", example = "9") long points,
		@Schema(description = "이긴 매치 수", example = "2") long wins,
		@Schema(description = "비긴 매치 수", example = "0") long draws,
		@Schema(description = "진 매치 수. 기권패도 셉니다.", example = "1") long losses,
		@Schema(description = "승률(%). 승 / (승 + 패)를 반올림한 값이고, 승과 패가 없으면 null입니다.",
				types = {"integer", "null"}, example = "67") Integer winRate,
		@Schema(description = RankingPlayerResponse.MATCH_COUNT_DESCRIPTION, example = "3") long matchCount,
		@Schema(description = "바로 위 순위의 점수에서 이 회원의 점수를 뺀 값. 1위이거나 순위가 없으면 null입니다.",
				types = {"integer", "null"}, example = "2") Long pointsToNextRank) {

	public static RankingSummaryResponse of(RankedPlayer player, Integer rankChange, Long pointsToNextRank) {
		PlayerScore score = player.score();
		return new RankingSummaryResponse(player.rank(), rankChange, score.points(), score.wins(), score.draws(),
				score.losses(), score.winRate(), score.matchCount(), pointsToNextRank);
	}

	public static RankingSummaryResponse unranked() {
		return new RankingSummaryResponse(null, null, 0, 0, 0, 0, null, 0, null);
	}
}
