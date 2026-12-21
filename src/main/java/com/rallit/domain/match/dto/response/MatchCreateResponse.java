package com.rallit.domain.match.dto.response;

import java.time.Instant;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record MatchCreateResponse(Long matchId,
		@Schema(description = "개설 즉시 RECRUITING입니다.") MatchStatus matchStatus,
		Long courtId, Long courtSlotId, Instant startsAt, Instant endsAt,
		@Schema(description = "모집 마감. 기존 신청 기한과 같은 경기 시작 1시간 전입니다.") Instant recruitmentDeadline,
		Instant createdAt) {

	public static MatchCreateResponse from(Match match) {
		var slot = match.getCourtSlot();
		return new MatchCreateResponse(match.getId(), match.getStatus(), slot.getCourt().getId(), slot.getId(),
				slot.getStartsAt(), slot.getEndsAt(), match.getRecruitmentDeadline(), match.getCreatedAt());
	}
}
