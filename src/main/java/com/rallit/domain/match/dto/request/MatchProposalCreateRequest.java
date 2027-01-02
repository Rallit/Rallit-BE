package com.rallit.domain.match.dto.request;

import java.util.Set;

import com.rallit.domain.match.dto.request.MatchCreateRequest.Reservation;
import com.rallit.domain.match.enums.MatchType;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record MatchProposalCreateRequest(
		@Schema(description = "제안을 받을 회원 ID", example = "11")
		@NotNull @Positive Long recipientUserId,
		@Schema(description = "내가 연 매치에서 고른 매치 ID(PLY-02-02). newMatch와 함께 보낼 수 없습니다.",
				types = {"integer", "null"}, example = "42")
		@Positive Long matchId,
		@Schema(description = "새로 입력한 경기(PLY-02-03). matchId와 함께 보낼 수 없습니다.")
		@Valid NewMatch newMatch,
		@Schema(description = "한 줄 메시지. 생략하거나 공백만 보내면 저장하지 않습니다.", types = {"string", "null"},
				maxLength = 100, example = "캔볼 포함입니다")
		@Size(max = 100) String message) {

	public record NewMatch(
			@Schema(description = "코트 예약 정보. 매치 개설과 같은 형식입니다.", requiredMode = Schema.RequiredMode.REQUIRED)
			@Valid @NotNull Reservation reservation,
			@ArraySchema(arraySchema = @Schema(description = "경기 방식. 1개 이상", requiredMode = Schema.RequiredMode.REQUIRED),
					minItems = 1)
			@NotEmpty Set<@NotNull MatchType> matchTypes,
			@Schema(description = "호스트를 제외한 남성 모집 인원", example = "1", maximum = "5")
			@NotNull @PositiveOrZero @Max(5) Integer maleRecruitCount,
			@Schema(description = "호스트를 제외한 여성 모집 인원", example = "0", maximum = "5")
			@NotNull @PositiveOrZero @Max(5) Integer femaleRecruitCount,
			@Schema(description = "참가자 1인당 참가비(원). 1,000원 이상 1,000,000원 이하입니다.", example = "10000",
					minimum = "1000", maximum = "1000000")
			@NotNull @Min(MatchCreateRequest.MIN_PARTICIPATION_FEE) @Max(MatchCreateRequest.MAX_PARTICIPATION_FEE)
			Integer participationFee,
			@Schema(description = "랭킹 매치로 제안할지 여부", example = "false")
			@NotNull Boolean ranked) {
	}
}
