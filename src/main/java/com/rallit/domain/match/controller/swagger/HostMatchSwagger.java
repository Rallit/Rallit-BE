package com.rallit.domain.match.controller.swagger;

import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.dto.response.HostMatchListItemResponse;
import com.rallit.domain.match.dto.response.MatchCancelResponse;
import com.rallit.domain.match.dto.response.MatchConfirmResponse;
import com.rallit.domain.match.dto.response.MatchRecruitmentExtendResponse;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.security.authentication.UserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "호스트 - 매치 관리", description = "'내가 연 매치' 화면(04-D)에서 호스트가 자신이 개설한 매치를 관리하는 API입니다.")
@SecurityRequirement(name = "bearerAuth")
public interface HostMatchSwagger {

	@Operation(summary = "내가 연 매치 목록",
			description = """
					매치 현황 화면(MCH-01)과 경기 제안 보내기 화면의 [내가 연 매치에서 고르기](PLY-02-02)에서 씁니다. `statuses`를 보내는지에 따라 나오는 매치가 다릅니다.

					**`statuses`를 보낼 때 (매치 현황)**

					- 내가 연 매치 중 보낸 상태이고 서울 기준 오늘 0시 이후에 시작하는 매치가 나옵니다. 모집 마감이 지난 `RECRUITING` 매치와 오늘 이미 끝난 매치도 나옵니다.
					- `CONFIRMED`를 보내면 오늘 경기가 끝나 완료된 매치도 함께 나옵니다. 이 매치의 `matchStatus`는 `COMPLETED`입니다.
					- `RECRUITING`(모집 중)과 `CONFIRMED`(확정)만 보낼 수 있습니다. `COMPLETED`를 포함해 다른 값이 섞여 있으면 400입니다.

					**`statuses`를 생략하거나 빈 값으로 보낼 때 (제안할 매치 고르기)**

					- 내가 연 매치 중 모집 중(`RECRUITING`)이고 모집 마감과 최종 마감(경기 시작 2시간 전)이 모두 지나지 않은 매치만 나옵니다.
					- `recipientUserId`로 제안받을 회원을 보내면 항목마다 `proposalBlockReason`이 추가됩니다. 그 회원에게 제안할 수 있으면 `null`이고, 제안할 수 없으면 아래 값입니다. 제안할 수 없는 매치도 목록에서 빠지지 않습니다.
					- 값은 지금 그 매치로 `POST /api/v1/proposals`를 요청하면 받을 오류 코드와 같습니다. 여러 이유에 해당하면 표에서 위에 있는 값입니다.
					- 조회한 뒤에 상태가 바뀔 수 있으므로 제안을 보낼 때 다시 검사합니다.

					| `proposalBlockReason` | 상황 |
					| --- | --- |
					| `RECIPIENT_NOT_ACCEPTING_PROPOSALS` | 제안을 받지 않는 회원입니다. 모든 매치가 이 값입니다 |
					| `GENDER_NOT_RECRUITED` | 매치가 그 회원의 성별을 모집하지 않습니다 |
					| `RECIPIENT_ALREADY_APPLIED` | 그 회원이 이미 신청했거나 참가 중입니다 |
					| `RECRUITMENT_FULL` | 그 회원의 성별 자리가 찼습니다 |
					| `PROPOSAL_REJECTED` | 그 회원이 이 매치의 제안을 거절했습니다 |
					| `PROPOSAL_DUPLICATED` | 이 매치로 보낸 제안이 응답 대기 중입니다 |

					**공통**

					- 경기 시작 시각이 빠른 순이고, 같으면 매치 ID가 작은 순입니다. 하나도 없으면 빈 목록입니다.
					- 항목은 홈의 매치 목록과 같은 형식입니다.
					- `CONFIRMED`는 참가 확정 인원으로 자리가 모두 찬 매치이거나, 인원 미달 매치를 호스트가 지금 인원으로 확정했거나 경기 시작 2시간 전에 서버가 자동으로 확정한 매치입니다. 정원이 차서 확정된 매치에 빈자리가 생기거나 확정된 매치에 자리를 잡은 신청자(확인 대기·참가 확정)가 한 명도 남지 않으면, 모집 마감 전에는 다시 `RECRUITING`이 됩니다. 모집 마감 뒤에 한 명도 남지 않으면 `CANCELED`가 됩니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = {
									@ExampleObject(name = "매치 현황",
											value = HostMatchApplicationExamples.HOST_MATCHES_BY_STATUS),
									@ExampleObject(name = "제안할 매치 고르기",
											value = HostMatchApplicationExamples.HOST_MATCHES),
									@ExampleObject(name = "제안받을 회원을 보낸 경우",
											value = HostMatchApplicationExamples.HOST_MATCHES_FOR_PROPOSAL),
									@ExampleObject(name = "연 매치 없음", value = MatchDiscoveryExamples.EMPTY_LIST)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "조회할 수 없는 상태가 있거나, `statuses`와 `recipientUserId`를 함께 보냈거나, 본인을 제안받을 회원으로 보냈거나, "
							+ "페이지 값이 올바르지 않거나 결과 범위를 벗어났습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "조회할 수 없는 상태", value = MatchDiscoveryExamples.BAD_REQUEST),
									@ExampleObject(name = "본인에게 제안", value = MatchProposalExamples.PROPOSAL_TO_SELF),
									@ExampleObject(name = "페이지 범위 초과",
											value = MatchDiscoveryExamples.PAGE_OUT_OF_RANGE)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
					description = "서비스 Bearer 토큰 누락, 만료 또는 인증 실패",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "인증 필요", value = HostMatchApplicationExamples.UNAUTHORIZED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
					description = "온보딩을 완료하지 않은 회원이 `recipientUserId`를 보냈습니다. 보내지 않으면 온보딩을 완료하지 않아도 조회할 수 있습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "온보딩 미완료",
									value = MatchProposalExamples.ONBOARDING_REQUIRED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "`recipientUserId`로 보낸 회원이 없거나 온보딩을 완료하지 않았습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "회원 없음", value = MatchProposalExamples.USER_NOT_FOUND)))
	})
	ResponseEntity<ApiResponse<PageResponse<HostMatchListItemResponse>>> list(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "조회할 매치 상태. 하나 이상 일치하면 포함합니다. "
					+ "`statuses=RECRUITING&statuses=CONFIRMED` 또는 `statuses=RECRUITING,CONFIRMED`로 전달할 수 있습니다. "
					+ "생략하면 모집 마감 전인 매치만 조회합니다.",
					array = @ArraySchema(schema = @Schema(type = "string",
							allowableValues = {"RECRUITING", "CONFIRMED"})))
			List<@NotNull MatchStatus> statuses,
			@Parameter(description = "경기 제안을 받을 회원 ID. 보내면 항목마다 그 회원에게 제안할 수 없는 이유 `proposalBlockReason`을 줍니다. "
					+ "`statuses`와 함께 보내면 400입니다.", example = "11")
			@Positive Long recipientUserId,
			@Parameter(description = "0부터 시작하는 페이지. 첫 페이지 이후 결과 범위를 벗어나면 400입니다.")
			@Min(0) @Max(10000) int page,
			@Parameter(description = "페이지당 요청할 최대 항목 수")
			@Min(1) @Max(50) int size);

	@Operation(summary = "매치 취소",
			description = """
					호스트가 모집 중(`RECRUITING`)이거나 확정(`CONFIRMED`)된 매치를 경기 시작 전까지 취소합니다(MCH-02-07).
					인원 미달 화면(MCH-02-06)의 [매치 취소]도 이 API를 쓰며, 이때 사유는 `NOT_ENOUGH_PLAYERS`로 미리 채웁니다.

					- 취소 사유 `reason`은 필수입니다. `WEATHER`(날씨 문제), `COURT_RESERVATION_CHANGED`(코트 예약 취소 또는 변경),
					  `NOT_ENOUGH_PLAYERS`(인원 부족), `PERSONAL_SCHEDULE_OR_INJURY`(개인 일정 또는 부상), `OTHER`(기타)
					- `OTHER`이면 `detail`에 직접 입력한 사유(100자 이내)를 보내야 합니다. 그 밖의 사유에서는 `detail`을 저장하지 않습니다.
					- 매치 상태는 `CANCELED`가 되고 매치 목록에서 빠집니다.
					- 취소 사유는 신청자 관리 조회(`match.cancellation`, MCH-02-08)와 참가자의 신청 상세(`match.cancellation`, MCH-04-05)에서 확인합니다.
					- 남은 참가 신청(`PENDING`, `PAYMENT_PENDING`, `PAYMENT_REPORTED`, `CONFIRMED`)은 모두 `CANCELED`가 되고 취소 사유는 `MATCH_CANCELED`입니다.
					  참가자의 신청 내역에서는 `cancelReason`으로 본인 취소와 구분합니다.
					- 응답 대기 중인 경기 제안은 모두 `EXPIRED`가 되고, 거절한 제안도 되돌릴 수 없습니다.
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
					description = "이미 취소됐거나 끝난 매치이거나 경기가 이미 시작됐습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "취소할 수 없는 매치", value = HostMatchApplicationExamples.MATCH_NOT_CANCELABLE),
									@ExampleObject(name = "경기 시작 후", value = HostMatchApplicationExamples.MATCH_CANCEL_CLOSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchCancelResponse>> cancel(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "호스트가 개설한 매치 ID", example = "42") Long matchId,
			@Valid MatchCancelRequest request);

	@Operation(summary = "인원 미달 - 마감 연장 후 모집 계속하기",
			description = """
					인원 미달 화면(MCH-02-06)에서 [마감 연장 후 모집 계속하기]를 고릅니다. 요청 본문 없이 호출합니다.

					- 신청 관리 조회의 `recruitment.underCapacityFollowUpRequired`가 `true`일 때만 고를 수 있습니다.
					- 모집 마감(`recruitmentDeadline`, 경기 시작 2시간 전)과 기존 참가자는 그대로이며, 선택 시각만 저장합니다.
					  아무것도 고르지 않아도 마감까지 모집은 이어집니다.
					- 연장했거나 아무것도 고르지 않은 채 경기 시작 2시간 전까지 자리가 남으면 서버가 1분 안에 자동으로 처리합니다.
					  자리를 잡은 신청자(확인 대기·참가 확정)가 있으면 지금 인원으로 진행하고, 없으면 매치를 취소(`NOT_ENOUGH_PLAYERS`)합니다. 호스트에게도 알림이 갑니다.
					- 고르고 나면 `underCapacityFollowUpRequired`가 `false`가 되어 인원 미달 화면을 다시 띄우지 않습니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "연장 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "연장", value = HostMatchApplicationExamples.EXTEND_RECRUITMENT))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
					description = "서비스 Bearer 토큰 누락, 만료 또는 인증 실패",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "인증 필요", value = HostMatchApplicationExamples.UNAUTHORIZED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
					description = "로그인한 회원이 이 매치의 호스트가 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "호스트 아님",
									value = HostMatchApplicationExamples.MATCH_FOLLOW_UP_NOT_HOST))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "매치가 없습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "매치 없음", value = HostMatchApplicationExamples.MATCH_NOT_FOUND))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "모집 중인 매치가 아니거나, 인원 미달 후속 조치를 고를 수 있는 상태가 아니거나(경기 24시간 전 이전, 정원 충족, "
							+ "이미 선택함), 모집 마감이 지났습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "모집 중 아님", value = HostMatchApplicationExamples.MATCH_NOT_RECRUITING),
									@ExampleObject(name = "후속 조치 대상 아님",
											value = HostMatchApplicationExamples.MATCH_NOT_UNDER_CAPACITY),
									@ExampleObject(name = "모집 마감", value = HostMatchApplicationExamples.MATCH_RECRUITMENT_CLOSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchRecruitmentExtendResponse>> extendRecruitment(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "호스트가 개설한 매치 ID", example = "42") Long matchId);

	@Operation(summary = "인원 미달 - 지금 인원으로 진행",
			description = """
					인원 미달 화면(MCH-02-06)에서 [지금 인원으로 진행]을 고릅니다. 요청 본문 없이 호출합니다.

					- 신청 관리 조회의 `recruitment.underCapacityFollowUpRequired`가 `true`이고, 자리를 잡은 신청자(확인 대기·참가 확정)가 1명 이상일 때만
					  고를 수 있습니다. 모집 마감(`recruitmentDeadline`, 경기 시작 2시간 전)까지만 고를 수 있고, 그 뒤에는 서버가 자동으로 처리합니다.
					- 매치 상태는 확정(`CONFIRMED`)이 되고 매치 목록에서 빠집니다. 이후 새 신청과 수락은 할 수 없습니다.
					- 남은 새 신청(`PENDING`)과 입금 대기는 모두 만료(`EXPIRED`)됩니다. 거절이 아니므로 신청자의 재신청을 막지 않습니다.
					  확인 대기는 지금 인원에 포함되고, 경기 시작 전까지 운영자가 입금을 확인하면 참가 확정됩니다.
					- 응답 대기 중인 경기 제안도 모두 `EXPIRED`가 됩니다.
					- 확정된 뒤 취소나 입금 안 됨으로 자리가 비면 호스트에게 알림이 갑니다. 자리를 잡은 신청자가 한 명도 남지 않으면
					  모집 마감 전에는 다시 모집 중(`RECRUITING`)이 되고, 마감 뒤에는 매치가 취소(`NOT_ENOUGH_PLAYERS`)됩니다.
					- 확정된 매치도 경기 시작 전까지 매치 취소 API로 취소할 수 있습니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "확정 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "확정", value = HostMatchApplicationExamples.CONFIRM))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
					description = "서비스 Bearer 토큰 누락, 만료 또는 인증 실패",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "인증 필요", value = HostMatchApplicationExamples.UNAUTHORIZED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
					description = "로그인한 회원이 이 매치의 호스트가 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "호스트 아님",
									value = HostMatchApplicationExamples.MATCH_FOLLOW_UP_NOT_HOST))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "매치가 없습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "매치 없음", value = HostMatchApplicationExamples.MATCH_NOT_FOUND))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "모집 중인 매치가 아니거나, 인원 미달 후속 조치를 고를 수 있는 상태가 아니거나, 모집 마감이 지났거나, "
							+ "자리를 잡은 신청자(확인 대기·참가 확정)가 없습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "모집 중 아님", value = HostMatchApplicationExamples.MATCH_NOT_RECRUITING),
									@ExampleObject(name = "후속 조치 대상 아님",
											value = HostMatchApplicationExamples.MATCH_NOT_UNDER_CAPACITY),
									@ExampleObject(name = "모집 마감", value = HostMatchApplicationExamples.MATCH_RECRUITMENT_CLOSED),
									@ExampleObject(name = "참가자 없음", value = HostMatchApplicationExamples.MATCH_NO_PARTICIPANTS)
							}))
	})
	ResponseEntity<ApiResponse<MatchConfirmResponse>> confirm(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "호스트가 개설한 매치 ID", example = "42") Long matchId);
}
