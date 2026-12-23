package com.rallit.domain.match.dto.response;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchStatus;

public record MatchCancelResponse(Long matchId, MatchStatus status, MatchCancellationInfo cancellation) {

	public static MatchCancelResponse from(Match match) {
		return new MatchCancelResponse(match.getId(), match.getStatus(), MatchCancellationInfo.from(match));
	}
}
