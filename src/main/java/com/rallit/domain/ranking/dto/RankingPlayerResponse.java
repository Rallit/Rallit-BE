package com.rallit.domain.ranking.dto;

import com.rallit.domain.ranking.model.PlayerScore;
import com.rallit.domain.ranking.model.RankedPlayer;
import com.rallit.domain.user.dto.ProfileImageResponse;
import com.rallit.domain.user.dto.UserProfileResponse;
import com.rallit.domain.user.entity.User;
import io.swagger.v3.oas.annotations.media.Schema;

public record RankingPlayerResponse(
		@Schema(description = "순위. 같은 값이면 같은 순위이고 다음 순위는 사람 수만큼 건너뜁니다.", example = "1") int rank,
		@Schema(description = RANK_CHANGE_DESCRIPTION, types = {"integer", "null"}, example = "1")
		Integer rankChange,
		Long userId, String nickname,
		@Schema(description = ProfileImageResponse.URL_DESCRIPTION + " 등록한 사진이 없으면 null입니다.",
				types = {"string", "null"}) String profileImageUrl,
		@Schema(allowableValues = {"1.0", "1.5", "2.0", "2.5", "3.0", "3.5", "4.0+"}) String ntrp,
		@Schema(description = "이긴 매치 수") long wins,
		@Schema(description = "비긴 매치 수") long draws,
		@Schema(description = "진 매치 수. 기권패도 셉니다.") long losses,
		@Schema(description = MATCH_COUNT_DESCRIPTION) long matchCount,
		@Schema(description = "이 기간에 받은 랭킹 포인트의 합. 음수일 수 있습니다.", example = "17") long points) {

	static final String RANK_CHANGE_DESCRIPTION = "오늘 0시(서울) 순위와의 차이. 오르면 양수, 내리면 음수, 같으면 0입니다. "
			+ "0시 순위는 0시 전에 확정된 결과로 다시 매긴 순위이며, 그때 순위가 없었으면 null입니다. "
			+ "기간의 첫날에는 모두 null입니다.";
	static final String MATCH_COUNT_DESCRIPTION = "참여한 랭킹 매치 수. 참석은 세고 노쇼는 세지 않아서 "
			+ "승, 무, 패를 더한 값과 다를 수 있습니다.";

	public static RankingPlayerResponse of(RankedPlayer player, Integer rankChange, User user) {
		PlayerScore score = player.score();
		return new RankingPlayerResponse(player.rank(), rankChange, user.getId(), user.getNickname(),
				user.getProfileImageKey() == null ? null : ProfileImageResponse.urlFor(user.getId()),
				UserProfileResponse.formatNtrp(user.getNtrp()),
				score.wins(), score.draws(), score.losses(), score.matchCount(), score.points());
	}
}
