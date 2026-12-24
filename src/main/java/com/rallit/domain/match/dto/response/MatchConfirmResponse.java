package com.rallit.domain.match.dto.response;

import java.time.Instant;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchStatus;

public record MatchConfirmResponse(Long matchId, MatchStatus status, Instant confirmedAt) {

	public static MatchConfirmResponse from(Match match) {
		return new MatchConfirmResponse(match.getId(), match.getStatus(), match.getConfirmedAt());
	}
}
