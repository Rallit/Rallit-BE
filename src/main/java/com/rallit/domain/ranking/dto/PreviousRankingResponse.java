package com.rallit.domain.ranking.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

public record PreviousRankingResponse(
		@Schema(description = "지난 기간의 첫날(서울)", example = "2027-01-18") LocalDate startDate,
		@Schema(description = "지난 기간의 마지막 날(서울)", example = "2027-01-24") LocalDate endDate,
		@Schema(description = "1위 회원. 공동 1위면 순위표에서 맨 앞에 나오는 한 명입니다. 순위에 오른 회원이 없으면 null입니다.",
				types = {"object", "null"}) Winner winner,
		@Schema(description = "내 순위. 지난 기간에 확정된 랭킹 매치가 없으면 null입니다.",
				types = {"object", "null"}) Mine me) {

	@Schema(name = "PreviousRankingWinner")
	public record Winner(Long userId, String nickname, @Schema(example = "16") long points) {
	}

	@Schema(name = "PreviousRankingMine")
	public record Mine(@Schema(example = "12") int rank, @Schema(example = "7") long points) {
	}
}
