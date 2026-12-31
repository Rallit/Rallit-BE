package com.rallit.domain.ranking.dto;

import com.rallit.domain.ranking.model.PlayerScore;
import com.rallit.domain.ranking.model.RankedPlayer;
import com.rallit.domain.user.dto.ProfileImageResponse;
import com.rallit.domain.user.entity.User;
import io.swagger.v3.oas.annotations.media.Schema;

public record FavoritePlayerResponse(
		Long userId, String nickname,
		@Schema(description = ProfileImageResponse.URL_DESCRIPTION + " 등록한 사진이 없으면 null입니다.",
				types = {"string", "null"}) String profileImageUrl,
		@Schema(description = "이번 달 포인트순 순위. 이번 달에 확정된 랭킹 매치가 없으면 null입니다.",
				types = {"integer", "null"}, example = "1") Integer rank,
		@Schema(description = RankingPlayerResponse.RANK_CHANGE_DESCRIPTION, types = {"integer", "null"}, example = "1")
		Integer rankChange,
		@Schema(description = "이번 달에 받은 랭킹 포인트의 합. 음수일 수 있고, 순위가 없으면 0입니다.", example = "17")
		long points,
		@Schema(description = "이번 달 승률(%). 승 / (승 + 패)를 반올림한 값이고, 승과 패가 없으면 null입니다.",
				types = {"integer", "null"}, example = "80") Integer winRate,
		@Schema(description = "이번 달 마지막 결과부터 이어진 승의 수. 참석과 노쇼는 건너뛰고 무승부와 패, 기권패에서 끊깁니다.",
				example = "4") int winStreak) {

	public static FavoritePlayerResponse of(User user, RankedPlayer player, Integer rankChange, int winStreak) {
		PlayerScore score = player.score();
		return new FavoritePlayerResponse(user.getId(), user.getNickname(), profileImageUrl(user), player.rank(),
				rankChange, score.points(), score.winRate(), winStreak);
	}

	public static FavoritePlayerResponse unranked(User user) {
		return new FavoritePlayerResponse(user.getId(), user.getNickname(), profileImageUrl(user), null, null, 0,
				null, 0);
	}

	private static String profileImageUrl(User user) {
		return user.getProfileImageKey() == null ? null : ProfileImageResponse.urlFor(user.getId());
	}
}
