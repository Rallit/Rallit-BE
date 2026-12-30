package com.rallit.domain.match.dto.response;

import com.rallit.domain.match.entity.MatchPlayerResult;
import com.rallit.domain.match.enums.MatchOutcome;
import com.rallit.domain.user.dto.ProfileImageResponse;
import com.rallit.domain.user.entity.User;
import io.swagger.v3.oas.annotations.media.Schema;

public record MatchPlayerResultResponse(Long userId, String nickname,
		@Schema(description = ProfileImageResponse.URL_DESCRIPTION + " 등록한 사진이 없으면 null입니다.",
				types = {"string", "null"}) String profileImageUrl,
		@Schema(description = "이긴 게임 수. 무효가 아닌데 `wins`와 `losses`가 모두 0이면 \"기록 없음\"입니다. 무효면 언제나 0입니다.") int wins,
		@Schema(description = "진 게임 수. 기권한 게임도 들어 있습니다.") int losses,
		@Schema(description = "매치 판정. `WIN` 승, `DRAW` 무, `LOSS` 패, `FORFEIT` 기권패, `ATTENDED` 참석, `NO_SHOW` 노쇼. "
				+ "게임이 하나도 없거나 무효면 null입니다. 랭킹 매치가 아니면 승, 무, 패와 null만 나옵니다.",
				types = {"string", "null"}) MatchOutcome outcome,
		@Schema(description = "이 매치로 받는 랭킹 포인트. 확정 전에는 지금 기록대로 확정될 때의 값입니다. "
				+ "게임이 하나도 없거나 무효면 0, 랭킹 매치가 아니면 null입니다.",
				types = {"integer", "null"}, example = "4") Integer points) {

	public static MatchPlayerResultResponse of(User user, MatchPlayerResult result) {
		return of(user, result.wins(), result.losses(), result.outcome(), result.points());
	}

	public static MatchPlayerResultResponse withoutResult(User user, boolean ranked) {
		return of(user, 0, 0, null, ranked ? 0 : null);
	}

	private static MatchPlayerResultResponse of(User user, int wins, int losses, MatchOutcome outcome,
			Integer points) {
		return new MatchPlayerResultResponse(user.getId(), user.getNickname(),
				user.getProfileImageKey() == null ? null : ProfileImageResponse.urlFor(user.getId()),
				wins, losses, outcome, points);
	}
}
