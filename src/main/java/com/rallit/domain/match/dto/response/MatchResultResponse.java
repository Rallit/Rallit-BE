package com.rallit.domain.match.dto.response;

import java.time.Instant;
import java.util.List;

import com.rallit.domain.match.enums.MatchResultStatus;
import com.rallit.domain.match.enums.MatchResultVoidReason;
import io.swagger.v3.oas.annotations.media.Schema;

public record MatchResultResponse(Long matchId,
		@Schema(description = "랭킹 매치이면 true. false면 포인트를 보여 주지 않습니다.") boolean ranked,
		@Schema(description = "`OPEN` 입력 중, `CONFIRMED` 확정, `VOID` 무효") MatchResultStatus status,
		@Schema(description = "무효인 이유. `NO_GAMES` 기록 없이 기한이 지남, `REPORTED` 신고 기준에 도달. 무효가 아니면 null입니다.",
				types = {"string", "null"}) MatchResultVoidReason voidReason,
		@Schema(description = "결과가 확정되는 시각. 경기 종료 72시간 뒤이고 이 시각부터 고칠 수 없습니다.") Instant resultConfirmAt,
		@Schema(description = "참가자. 호스트가 먼저 나옵니다.") List<MatchPlayerResultResponse> players,
		@Schema(description = "게임 기록. 처음 저장한 순서이며 \"게임 N\"은 이 목록의 순서입니다. 무효가 되어도 그대로 나옵니다.")
		List<MatchGameResponse> games,
		MatchResultReportSummary report) {
}
