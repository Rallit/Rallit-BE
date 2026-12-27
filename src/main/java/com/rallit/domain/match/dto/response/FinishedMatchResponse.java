package com.rallit.domain.match.dto.response;

import java.time.Duration;
import java.time.Instant;

import com.rallit.domain.match.entity.Match;
import io.swagger.v3.oas.annotations.media.Schema;

public record FinishedMatchResponse(
		@Schema(description = "경기 결과가 확정되는 시각. 경기 종료 72시간 뒤입니다.") Instant resultConfirmAt,
		MatchListItemResponse match) {

	public static FinishedMatchResponse from(Match match, long occupiedSeats, Duration resultConfirmPeriod) {
		return new FinishedMatchResponse(match.getCourtSlot().getEndsAt().plus(resultConfirmPeriod),
				MatchListItemResponse.from(match, occupiedSeats));
	}
}
