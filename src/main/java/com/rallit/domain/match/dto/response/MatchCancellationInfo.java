package com.rallit.domain.match.dto.response;

import java.time.Instant;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchCancelReason;
import com.rallit.domain.match.enums.MatchStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record MatchCancellationInfo(MatchCancelReason reason,
		@Schema(description = "reason이 OTHER일 때 직접 입력한 사유", types = {"string", "null"}) String detail,
		Instant canceledAt) {

	public static MatchCancellationInfo from(Match match) {
		if (match.getStatus() != MatchStatus.CANCELED) {
			return null;
		}
		return new MatchCancellationInfo(match.getCancelReason(), match.getCancelReasonDetail(), match.getCanceledAt());
	}
}
