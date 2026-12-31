package com.rallit.domain.ranking.dto;

import java.time.YearMonth;

import io.swagger.v3.oas.annotations.media.Schema;

public record RankBadgeResponse(
		@Schema(description = "순위를 매긴 달(서울)", type = "string", example = "2026-12") YearMonth month,
		@Schema(description = "그달의 포인트순 순위", example = "3") int rank) {
}
