package com.rallit.domain.match.dto.response;

import com.rallit.domain.match.entity.Match;
import io.swagger.v3.oas.annotations.media.Schema;

public record HostMatchListItemResponse(
		MatchListItemResponse match,
		@Schema(description = "경기 제안용으로 만들어 홈에 공개하지 않은 매치인지 여부") boolean hidden) {

	public static HostMatchListItemResponse from(Match match, long occupiedSeats) {
		return new HostMatchListItemResponse(MatchListItemResponse.from(match, occupiedSeats), match.isHidden());
	}
}
