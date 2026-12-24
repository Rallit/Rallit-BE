package com.rallit.domain.match.controller.swagger;

import com.rallit.domain.match.dto.request.MatchCreateRequest;
import com.rallit.domain.match.dto.response.MatchCreateResponse;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.security.authentication.UserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "매치 개설", description = "예약 내역 캡처로 코트·날짜·시간을 자동 입력하고, 코트 예약 정보와 모집 조건으로 매치를 개설합니다.")
@SecurityRequirement(name = "bearerAuth")
public interface MatchCreationSwagger {

	@Operation(summary = "매치 개설",
			description = """
					코트 예약 정보와 모집 조건으로 코트 예약과 매치를 한 번에 저장하고 즉시 모집을 시작합니다.

					- 호스트는 참가 인원에 포함됩니다. 전체 인원은 `1 + 남성 모집 인원 + 여성 모집 인원`이며 2~6명입니다.
					- 모집 마감은 기존 신청 기한과 같은 경기 시작 1시간 전으로 정합니다.
					- 예약 날짜는 오늘(서울 기준)부터 14일 뒤까지 선택할 수 있습니다.
					- 이용 시작·종료 시각은 정시(예: 14:00)만 선택할 수 있습니다.
					- 예약 인증이나 운영자 검수 없이 바로 `RECRUITING` 상태로 모집합니다.
					- 다른 호스트는 같은 코트·코트 번호·시간대로도 개설할 수 있습니다. 같은 호스트가 취소되지 않은 매치와
					  같은 코트·코트 번호에 시간이 겹치게 개설하면 409를 반환합니다. 중복 요청도 같은 방식으로 막습니다.
					- 경기 제안용으로 만든 비공개 매치에 답장 기한이 남은 제안도 참가자도 없으면, 겹치는 새 매치를 개설할 때 자동으로 취소합니다.
					""")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", useReturnTypeSchema = true)
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
			description = "입력값(COMMON400), 예약 날짜(MATCH_RESERVATION_DATE_OUT_OF_RANGE), "
					+ "예약 시간(MATCH_INVALID_SCHEDULE, MATCH_TIME_NOT_ON_THE_HOUR, MATCH_START_TOO_SOON), "
					+ "모집 인원(MATCH_INVALID_RECRUIT_COUNT), 성별 조건(MATCH_SAME_GENDER_CONFLICT, "
					+ "MATCH_TYPE_GENDER_CONFLICT) 또는 NTRP(MATCH_INVALID_RECRUITMENT_NTRP)가 유효하지 않습니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "회원 인증이 필요합니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
			description = "온보딩을 완료해야 매치를 개설할 수 있습니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
			description = "코트(COURT_NOT_FOUND)를 찾을 수 없습니다.",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
			description = "같은 코트 번호에 시간이 겹치는 매치를 이미 개설했습니다(MATCH_DUPLICATED).",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	ResponseEntity<ApiResponse<MatchCreateResponse>> create(
			@Parameter(hidden = true) UserDetails principal,
			@Valid MatchCreateRequest request);
}
