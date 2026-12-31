package com.rallit.domain.match.dto.request;

import com.rallit.domain.match.enums.MatchResultReportReason;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record MatchResultReportRequest(
		@Schema(description = "신고 사유. `RESULT_MISMATCH` 실제 경기와의 불일치, `DISHONEST_INPUT` 플레이어의 부정한 입력, "
				+ "`OTHER` 기타(직접 입력)", example = "RESULT_MISMATCH")
		@NotNull MatchResultReportReason reason,
		@Schema(description = "직접 입력한 신고 내용. reason이 `OTHER`일 때만 필수이고 그 밖에는 저장하지 않습니다. "
				+ "앞뒤 공백을 빼고 10자 이상 100자 이하입니다.", types = {"string", "null"}, minLength = 10, maxLength = 100)
		String detail) {
}
