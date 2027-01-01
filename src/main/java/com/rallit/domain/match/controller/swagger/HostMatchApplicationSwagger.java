package com.rallit.domain.match.controller.swagger;

import com.rallit.domain.match.dto.response.HostMatchApplicationListResponse;
import com.rallit.domain.match.dto.response.MatchApplicationAcceptResponse;
import com.rallit.domain.match.dto.response.MatchApplicationRejectResponse;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "호스트 - 참가 신청자 관리",
		description = "'내가 연 매치' 화면(04-D)에서 호스트가 자신이 개설한 매치의 새 신청을 수락·거절하고 모집 현황을 확인하는 API입니다.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
		@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
				description = "서비스 Bearer 토큰 누락, 만료 또는 인증 실패",
				content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
						schema = @Schema(implementation = ApiResponse.class),
						examples = @ExampleObject(name = "인증 필요", value = HostMatchApplicationExamples.UNAUTHORIZED))),
		@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
				description = "로그인한 회원이 이 매치의 호스트가 아닙니다.",
				content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
						schema = @Schema(implementation = ApiResponse.class),
						examples = @ExampleObject(name = "호스트 아님", value = HostMatchApplicationExamples.NOT_MATCH_HOST)))
})
public interface HostMatchApplicationSwagger {

	@Operation(summary = "참가 신청자 관리 화면 조회",
			description = """
					'내가 연 매치' 화면 데이터를 조회합니다.

					- 모집 현황 `2/4` — `recruitment.currentParticipantCount` / `recruitment.capacity`. 호스트와 자리를 잡은 인원(확인 대기·참가 확정)을 셉니다.
					- 새 신청 — `pendingApplications`
					- 참가자 — `participants` (첫 항목이 `host: true`인 호스트 본인). 수락한 신청이 모두 들어갑니다.
					- 참가자 배지 — `status`가 `PAYMENT_PENDING`(입금 대기), `PAYMENT_REPORTED`(확인 대기), `CONFIRMED`(참가 확정)입니다.
					  게스트가 [입금했어요]를 누르면 확인 대기가 되면서 자리를 잡습니다. 입금 대기는 자리를 잡지 않아서, 같은 성별 자리가 남았으면 더 수락할 수 있습니다.
					- 인원 미달 화면(MCH-02-06) — `recruitment.underCapacityFollowUpRequired`가 `true`이면 후속 조치 팝업을 띄웁니다.
					  모집 중이고 경기 시작 24시간 전이 지났는데 자리가 남았고 후속 조치를 아직 고르지 않은 경우입니다.
					  이 화면에서도 새 신청 수락·거절은 모집 마감(경기 시작 2시간 전)까지 그대로 할 수 있습니다.
					- 취소된 매치(MCH-02-08) — `match.cancellation`에 취소 사유와 시각이 있고, `participants`에는
					  취소 시점에 자리를 잡은 신청자(확인 대기·참가 확정)가 `CANCELED`로 표시됩니다. 새 신청은 비어 있습니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "신청 관리 화면", value = HostMatchApplicationExamples.LIST))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "매치가 없습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "매치 없음", value = HostMatchApplicationExamples.MATCH_NOT_FOUND)))
	})
	ResponseEntity<ApiResponse<HostMatchApplicationListResponse>> getApplications(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "호스트가 개설한 매치 ID", example = "42") Long matchId);

	@Operation(summary = "새 신청 수락",
			description = """
					새 신청을 수락합니다. 수락하면 입금 대기(`PAYMENT_PENDING`)가 되고 참가자 목록에 표시됩니다.
					게스트가 랠릿 계좌로 참가비를 보내고 [입금했어요]를 누르면 자리를 잡고(`PAYMENT_REPORTED`), 운영자가 입금을 확인하면 참가 확정(`CONFIRMED`)됩니다.
					입금 기한(`paymentDueAt`)은 수락 후 24시간과 경기 시작 2시간 전 중 빠른 시각입니다.
					입금 대기는 자리를 잡지 않아서, 같은 성별 자리가 남았으면 수락할 수 있습니다.
					모집 마감이나 최종 마감(경기 시작 2시간 전)이 지나면 수락할 수 없습니다.
					수락 기한(신청 후 24시간과 경기 시작 2시간 전 중 빠른 시각)이 지난 신청은 수락할 수 없고(`ACCEPT_DUE_PASSED`), 서버가 1분 안에 만료합니다.
					이 회원에게 같은 매치로 보낸 제안이 응답 대기 중이면 그 제안도 수락(`ACCEPTED`)이 됩니다.

					성공하면 조회 API를 다시 호출해 화면을 갱신하세요.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "수락 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "수락", value = HostMatchApplicationExamples.ACCEPT))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "매치가 없거나 이 매치의 신청이 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "매치 없음", value = HostMatchApplicationExamples.MATCH_NOT_FOUND),
									@ExampleObject(name = "신청 없음", value = HostMatchApplicationExamples.APPLICATION_NOT_FOUND)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "해당 성별 자리가 다 찼거나, 이미 처리된 신청이거나, 수락 기한이 지났거나, 모집이 끝난 매치입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "성별 잔여석 없음", value = HostMatchApplicationExamples.SEAT_UNAVAILABLE),
									@ExampleObject(name = "이미 처리된 신청",
											value = HostMatchApplicationExamples.APPLICATION_NOT_PENDING),
									@ExampleObject(name = "수락 기한 지남", value = HostMatchApplicationExamples.ACCEPT_DUE_PASSED),
									@ExampleObject(name = "모집 중 아님", value = HostMatchApplicationExamples.MATCH_NOT_RECRUITING),
									@ExampleObject(name = "모집 마감", value = HostMatchApplicationExamples.MATCH_RECRUITMENT_CLOSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchApplicationAcceptResponse>> accept(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "호스트가 개설한 매치 ID", example = "42") Long matchId,
			@Parameter(description = "pendingApplications의 applicationId", example = "103")
			Long applicationId);

	@Operation(summary = "새 신청 거절",
			description = """
					새 신청을 거절합니다. 요청 본문 없이 호출합니다. 거절된 회원은 같은 매치에 다시 신청할 수 없습니다.
					수락 기한이 지난 신청은 거절할 수 없고(`ACCEPT_DUE_PASSED`), 서버가 1분 안에 만료합니다.
					이 회원에게 같은 매치로 보낸 제안이 응답 대기 중이면 그 제안은 만료(`EXPIRED`)됩니다.

					성공하면 조회 API를 다시 호출해 화면을 갱신하세요.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "거절 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "거절", value = HostMatchApplicationExamples.REJECT))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "매치가 없거나 이 매치의 신청이 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "매치 없음", value = HostMatchApplicationExamples.MATCH_NOT_FOUND),
									@ExampleObject(name = "신청 없음", value = HostMatchApplicationExamples.APPLICATION_NOT_FOUND)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "이미 처리된 신청이거나 수락 기한이 지났습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "이미 처리된 신청",
											value = HostMatchApplicationExamples.APPLICATION_NOT_PENDING),
									@ExampleObject(name = "수락 기한 지남", value = HostMatchApplicationExamples.ACCEPT_DUE_PASSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchApplicationRejectResponse>> reject(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "호스트가 개설한 매치 ID", example = "42") Long matchId,
			@Parameter(description = "pendingApplications의 applicationId", example = "103")
			Long applicationId);

	@Operation(summary = "신청 거절 되돌리기",
			description = """
					거절한 직후 스낵바(MCH-02-02)의 [취소]에서 씁니다. 요청 본문 없이 호출합니다.

					- 거절한 신청을 새 신청(`PENDING`)으로 되돌리고, 신청자 알림 목록의 거절 알림을 지웁니다.
					- 이미 보낸 거절 푸시 알림은 회수되지 않습니다.
					- 매치가 모집 중이고 모집 마감과 최종 마감(경기 시작 2시간 전) 전일 때만 되돌릴 수 있습니다.
					- 그 성별의 자리(확인 대기·참가 확정)가 이미 찼으면 되돌릴 수 없습니다(`SEAT_UNAVAILABLE`).
					- 수락 기한이 지난 신청은 되돌릴 수 없습니다(`ACCEPT_DUE_PASSED`).
					- 거절한 뒤 다시 제안해서 그 회원이 수락했으면 되돌릴 수 없습니다(`APPLICATION_DUPLICATED`).
					- 거절할 때 만료된 제안은 응답 대기로 돌아가지 않습니다.

					성공하면 조회 API를 다시 호출해 화면을 갱신하세요.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "거절 되돌리기 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "거절 되돌리기",
									value = HostMatchApplicationExamples.REJECTION_CANCELED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "매치가 없거나 이 매치의 신청이 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "매치 없음", value = HostMatchApplicationExamples.MATCH_NOT_FOUND),
									@ExampleObject(name = "신청 없음", value = HostMatchApplicationExamples.APPLICATION_NOT_FOUND)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "거절한 신청이 아니거나, 수락 기한이 지났거나, 진행 중인 다른 신청이 있거나, "
							+ "해당 성별 자리가 다 찼거나, 모집이 끝난 매치입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "거절한 신청 아님",
											value = HostMatchApplicationExamples.APPLICATION_NOT_REJECTED),
									@ExampleObject(name = "수락 기한 지남", value = HostMatchApplicationExamples.ACCEPT_DUE_PASSED),
									@ExampleObject(name = "진행 중인 신청 있음",
											value = MatchProposalExamples.APPLICATION_DUPLICATED),
									@ExampleObject(name = "성별 잔여석 없음", value = HostMatchApplicationExamples.SEAT_UNAVAILABLE),
									@ExampleObject(name = "모집 중 아님", value = HostMatchApplicationExamples.MATCH_NOT_RECRUITING),
									@ExampleObject(name = "모집 마감", value = HostMatchApplicationExamples.MATCH_RECRUITMENT_CLOSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchApplicationRejectResponse>> cancelRejection(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "호스트가 개설한 매치 ID", example = "42") Long matchId,
			@Parameter(description = "거절한 신청의 applicationId", example = "103")
			Long applicationId);
}
