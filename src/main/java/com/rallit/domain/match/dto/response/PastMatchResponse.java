package com.rallit.domain.match.dto.response;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.enums.PastMatchResult;
import io.swagger.v3.oas.annotations.media.Schema;

public record PastMatchResponse(
		@Schema(description = "카드 배지. COMPLETED 완료, CANCELED 취소. 내가 참가를 취소했으면 매치가 열렸어도 CANCELED입니다.")
		PastMatchResult result,
		@Schema(description = "내가 연 매치인지 여부") boolean hosted,
		@Schema(description = "내 참가 신청 ID. 내가 연 매치이면 null입니다.", types = {"integer", "null"}) Long applicationId,
		MatchListItemResponse match) {

	public static PastMatchResponse of(Match match, MatchApplication myApplication, long occupiedSeats) {
		boolean canceled = match.getStatus() == MatchStatus.CANCELED
				|| (myApplication != null && myApplication.getStatus() == MatchApplicationStatus.CANCELED);
		return new PastMatchResponse(canceled ? PastMatchResult.CANCELED : PastMatchResult.COMPLETED,
				myApplication == null, myApplication == null ? null : myApplication.getId(),
				MatchListItemResponse.from(match, occupiedSeats));
	}
}
