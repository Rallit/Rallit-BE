package com.rallit.domain.match.dto.response;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

public record MatchResultReportSummary(
		@Schema(description = "지금까지 접수된 신고 수") int count,
		@Schema(description = "무효가 되는 신고 수. 참가자의 3/4 이상입니다. "
				+ "\"신고 N건이 더 접수되면\"의 N은 `requiredCount - count`입니다.") int requiredCount,
		@Schema(description = "내가 신고했으면 true") boolean reportedByMe,
		@Schema(description = "신고 마감 시각. 확정 7일 뒤이고 이 시각부터 신고할 수 없습니다.") Instant closesAt) {
}
