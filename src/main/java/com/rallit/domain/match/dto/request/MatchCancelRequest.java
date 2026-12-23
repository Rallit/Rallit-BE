package com.rallit.domain.match.dto.request;

import com.rallit.domain.match.enums.MatchCancelReason;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MatchCancelRequest(
		@Schema(description = "취소 사유", example = "NOT_ENOUGH_PLAYERS") @NotNull MatchCancelReason reason,
		@Schema(description = "직접 입력한 취소 사유. reason이 OTHER일 때만 필수이고 그 밖에는 저장하지 않습니다.",
				maxLength = 100) @Size(max = 100) String detail) {
}
