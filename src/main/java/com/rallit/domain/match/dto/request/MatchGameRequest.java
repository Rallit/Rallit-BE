package com.rallit.domain.match.dto.request;

import java.util.Set;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record MatchGameRequest(
		@ArraySchema(arraySchema = @Schema(description = "이긴 쪽 회원 ID. 참가자가 2명이고 기권한 사람만 고르면 비워도 됩니다."),
				schema = @Schema(example = "1"))
		Set<@NotNull Long> winnerUserIds,
		@ArraySchema(arraySchema = @Schema(description = "진 쪽 회원 ID. 기권한 사람은 넣어도 되고 빼도 됩니다."),
				schema = @Schema(example = "2"))
		Set<@NotNull Long> loserUserIds,
		@ArraySchema(arraySchema = @Schema(description = "기권한 회원 ID. 없으면 비웁니다."),
				schema = @Schema(example = "2"))
		Set<@NotNull Long> forfeitUserIds,
		@Schema(description = "이긴 쪽 스코어. 선택", types = {"integer", "null"}, example = "6")
		@Min(0) @Max(99) Integer winnerScore,
		@Schema(description = "진 쪽 스코어. 선택", types = {"integer", "null"}, example = "4")
		@Min(0) @Max(99) Integer loserScore) {

	public MatchGameRequest {
		winnerUserIds = winnerUserIds == null ? Set.of() : winnerUserIds;
		loserUserIds = loserUserIds == null ? Set.of() : loserUserIds;
		forfeitUserIds = forfeitUserIds == null ? Set.of() : forfeitUserIds;
	}
}
