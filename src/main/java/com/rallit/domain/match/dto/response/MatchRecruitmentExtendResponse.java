package com.rallit.domain.match.dto.response;

import java.time.Instant;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record MatchRecruitmentExtendResponse(Long matchId, MatchStatus status,
		@Schema(description = "모집 마감. 연장해도 경기 시작 1시간 전 그대로입니다.") Instant recruitmentDeadline,
		@Schema(description = "'마감 연장 후 모집 계속하기'를 고른 시각") Instant recruitmentExtendedAt) {

	public static MatchRecruitmentExtendResponse from(Match match) {
		return new MatchRecruitmentExtendResponse(match.getId(), match.getStatus(), match.getRecruitmentDeadline(),
				match.getRecruitmentExtendedAt());
	}
}
