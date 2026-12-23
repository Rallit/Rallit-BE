package com.rallit.domain.match.controller.swagger;

import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.dto.response.MatchCancelResponse;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.security.authentication.UserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "호스트 - 매치 관리", description = "'내가 연 매치' 화면(04-D)에서 호스트가 자신이 개설한 매치를 관리하는 API입니다.")
@SecurityRequirement(name = "bearerAuth")
public interface HostMatchSwagger {

	@Operation(summary = "매치 취소",
			description = """
					호스트가 모집 중(`RECRUITING`)인 매치를 경기 시작 전까지 취소합니다(MCH-02-07).

					- 취소 사유 `reason`은 필수입니다. `WEATHER`(날씨 문제), `COURT_RESERVATION_CHANGED`(코트 예약 취소 또는 변경),
					  `NOT_ENOUGH_PLAYERS`(인원 부족), `PERSONAL_SCHEDULE_OR_INJURY`(개인 일정 또는 부상), `OTHER`(기타)
					- `OTHER`이면 `detail`에 직접 입력한 사유(100자 이내)를 보내야 합니다. 그 밖의 사유에서는 `detail`을 저장하지 않습니다.
					- 매치 상태는 `CANCELED`가 되고 매치 목록에서 빠집니다.
					- 취소 사유는 신청자 관리 조회(`match.cancellation`, MCH-02-08)와 참가자의 신청 상세(`match.cancellation`, MCH-04-05)에서 확인합니다.
					- 남은 참가 신청(`PENDING`, `PAYMENT_PENDING`, `CONFIRMED`)은 모두 `CANCELED`가 되고 취소 사유는 `MATCH_CANCELED`입니다.
					  참가자의 신청 내역에서는 `cancelReason`으로 본인 취소와 구분합니다.
					- 취소한 매치와 같은 코트·코트 번호·시간대로 다시 개설할 수 있습니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "취소 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "취소", value = HostMatchApplicationExamples.CANCEL))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "취소 사유가 없거나, 기타를 선택하고 사유를 입력하지 않았거나, 직접 입력이 100자를 넘었습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "직접 입력 누락",
									value = HostMatchApplicationExamples.MATCH_CANCEL_DETAIL_REQUIRED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
					description = "서비스 Bearer 토큰 누락, 만료 또는 인증 실패",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "인증 필요", value = HostMatchApplicationExamples.UNAUTHORIZED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
					description = "로그인한 회원이 이 매치의 호스트가 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "호스트 아님", value = HostMatchApplicationExamples.MATCH_NOT_HOST))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "매치가 없습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "매치 없음", value = HostMatchApplicationExamples.MATCH_NOT_FOUND))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "모집 중인 매치가 아니거나 경기가 이미 시작됐습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "모집 중 아님", value = HostMatchApplicationExamples.MATCH_NOT_RECRUITING),
									@ExampleObject(name = "경기 시작 후", value = HostMatchApplicationExamples.MATCH_CANCEL_CLOSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchCancelResponse>> cancel(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "호스트가 개설한 매치 ID", example = "42") Long matchId,
			@Valid MatchCancelRequest request);
}
