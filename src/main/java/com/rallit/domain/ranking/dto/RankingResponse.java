package com.rallit.domain.ranking.dto;

import java.time.LocalDate;
import java.util.List;

import com.rallit.global.apiPayload.PageResponse;
import io.swagger.v3.oas.annotations.media.Schema;

public record RankingResponse(
		@Schema(description = "기간의 첫날(서울)", example = "2027-01-01") LocalDate startDate,
		@Schema(description = "기간의 마지막 날(서울)", example = "2027-01-31") LocalDate endDate,
		@Schema(description = "마지막 날까지 남은 날. 마지막 날은 0입니다.", example = "3") int remainingDays,
		PageResponse<RankingPlayerResponse> players,
		@Schema(description = "순위표에서 내 바로 위 회원, 나, 바로 아래 회원. 페이지와 상관없이 같고, "
				+ "내 순위가 없으면 빈 목록입니다.") List<RankingPlayerResponse> nearMe) {
}
