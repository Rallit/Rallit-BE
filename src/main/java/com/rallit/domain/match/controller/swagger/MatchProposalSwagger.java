package com.rallit.domain.match.controller.swagger;

import com.rallit.domain.match.dto.request.MatchProposalCreateRequest;
import com.rallit.domain.match.dto.response.MatchProposalAcceptResponse;
import com.rallit.domain.match.dto.response.MatchProposalResponse;
import com.rallit.domain.match.dto.response.ReceivedProposalResponse;
import com.rallit.domain.match.dto.response.SentProposalResponse;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "경기 제안", description = "플레이어에게 경기를 제안하고, 받은 제안과 보낸 제안을 확인하는 API입니다.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
		description = "서비스 Bearer 토큰 누락, 만료 또는 인증 실패",
		content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
				schema = @Schema(implementation = ApiResponse.class),
				examples = @ExampleObject(name = "인증 필요", value = MatchDiscoveryExamples.UNAUTHORIZED))))
public interface MatchProposalSwagger {

	@Operation(summary = "경기 제안 보내기",
			description = """
					경기 제안 보내기 화면(PLY-02-02, PLY-02-03)의 [제안 보내기]에서 씁니다.

					- [내가 연 매치에서 고르기]는 `matchId`만, [새로 입력]은 `newMatch`만 보냅니다. 둘 다 보내거나 둘 다 비우면 400입니다.
					- `newMatch`는 매치 개설과 같은 검증을 거쳐 새 매치로 저장하고 바로 모집을 시작합니다. 홈에 공개되어 다른 회원도 신청할 수 있고,
					  제안이 거절되거나 만료돼도 모집은 계속됩니다. 모집 인원에는 제안받을 회원의 성별 자리가 있어야 합니다.
					- 답장 기한 `replyDueAt`은 보낸 뒤 24시간과 경기 시작 1시간 전 중 이른 시각입니다.
					- 한 매치로 여러 회원에게 제안할 수 있습니다. 남은 자리보다 많이 보낼 수 있고 먼저 수락한 회원이 참가합니다.
					- 응답 대기 중이거나 거절한 회원에게는 같은 매치로 다시 제안할 수 없습니다. 답장 기한이 지났거나, 수락한 뒤 참가를 취소했거나 입금 기한이 지난 회원에게는 다시 제안할 수 있습니다.
					- 이미 연 매치와 같은 코트 번호에 시간이 겹치게 새로 입력하면 `MATCH_DUPLICATED`(409)입니다. 다른 회원에게도 제안하려면
					  [내가 연 매치에서 고르기]에서 그 매치를 고릅니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "제안 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "응답 대기", value = MatchProposalExamples.PROPOSED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "입력값이 올바르지 않거나, 매치를 하나만 고르지 않았거나, 본인에게 제안했습니다. "
							+ "`newMatch`의 예약 정보와 모집 조건 오류는 매치 개설과 같습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "매치 선택 오류", value = MatchProposalExamples.PROPOSAL_MATCH_REQUIRED),
									@ExampleObject(name = "본인에게 제안", value = MatchProposalExamples.PROPOSAL_TO_SELF)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
					description = "온보딩을 완료하지 않았거나, 내가 연 매치가 아니거나, 매치가 제안받을 회원의 성별을 모집하지 않습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "온보딩 미완료", value = MatchProposalExamples.ONBOARDING_REQUIRED),
									@ExampleObject(name = "호스트 아님", value = MatchProposalExamples.MATCH_NOT_HOST),
									@ExampleObject(name = "모집 성별 아님", value = MatchProposalExamples.GENDER_NOT_RECRUITED)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "제안받을 회원이나 매치, 코트가 없습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "회원 없음", value = MatchProposalExamples.USER_NOT_FOUND),
									@ExampleObject(name = "매치 없음", value = MatchDiscoveryExamples.MATCH_NOT_FOUND)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "제안을 받지 않는 회원이거나, 이미 제안했거나 거절한 회원이거나, 이미 신청했거나 참가 중인 회원입니다. "
							+ "모집이 끝났거나 자리가 찬 매치, 같은 코트와 시간에 이미 연 매치가 있는 경우도 409입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "제안을 받지 않는 회원",
											value = MatchProposalExamples.RECIPIENT_NOT_ACCEPTING_PROPOSALS),
									@ExampleObject(name = "이미 제안한 회원", value = MatchProposalExamples.PROPOSAL_DUPLICATED),
									@ExampleObject(name = "거절한 회원", value = MatchProposalExamples.PROPOSAL_REJECTED),
									@ExampleObject(name = "이미 신청한 회원", value = MatchProposalExamples.RECIPIENT_ALREADY_APPLIED),
									@ExampleObject(name = "자리 없음", value = MatchProposalExamples.RECRUITMENT_FULL),
									@ExampleObject(name = "모집 중 아님", value = HostMatchApplicationExamples.MATCH_NOT_RECRUITING),
									@ExampleObject(name = "모집 마감", value = HostMatchApplicationExamples.MATCH_RECRUITMENT_CLOSED),
									@ExampleObject(name = "겹치는 매치 있음", value = MatchProposalExamples.MATCH_DUPLICATED)
							}))
	})
	ResponseEntity<ApiResponse<MatchProposalResponse>> propose(
			@Parameter(hidden = true) UserDetails principal,
			@Valid MatchProposalCreateRequest request);

	@Operation(summary = "받은 제안 수락",
			description = """
					제안 확인 시트(PLY-03-01)의 [수락하기]에서 씁니다. 제안받은 회원만 할 수 있습니다.

					- 호스트의 추가 승인 없이 입금 대기(`PAYMENT_PENDING`) 상태의 참가 신청이 생깁니다. 이어지는 MCH-03-02는 응답의 `applicationId`로 신청 상세를 조회합니다.
					- 그 뒤 결제, 입금 확인, 참가 취소는 호스트가 수락한 일반 신청과 같습니다. 참가는 입금이 확인되면 확정되고, 자리보다 많은 회원이 수락하면 먼저 확인된 회원이 참가합니다.
					- 같은 매치에 직접 넣어 둔 수락 대기 신청이 있으면 새로 만들지 않고 그 신청이 입금 대기로 바뀝니다.
					- 시간이 겹치는 다른 매치의 수락 대기(`PENDING`) 신청은 자동으로 취소됩니다. 끝나는 시각과 시작 시각이 같으면 겹치지 않습니다. 입금 대기, 확인 대기, 참가 확정인 신청은 그대로 둡니다.
					- 자동으로 취소된 신청은 `cancelReason`이 `SCHEDULE_CONFLICT`입니다.

					수락할 수 없으면 `code`로 안내창 문구를 나눕니다.

					| `code` | 안내창 |
					| --- | --- |
					| `PROPOSAL_NOT_PENDING` | 이미 답한 제안 |
					| `MATCH_CANCELED` | 매치가 취소됨 |
					| `PROPOSAL_EXPIRED` | 답장 기한이 지남 |
					| `MATCH_NOT_RECRUITING`, `MATCH_RECRUITMENT_CLOSED`, `RECRUITMENT_FULL` | 모집이 종료됨 |
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "수락 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "수락", value = MatchProposalExamples.ACCEPTED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
					description = "매치가 내 성별을 모집하지 않습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "모집 성별 아님",
									value = MatchProposalExamples.GENDER_NOT_RECRUITED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "없는 제안이거나 내가 받은 제안이 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "받은 제안 아님",
									value = MatchProposalExamples.PROPOSAL_NOT_FOUND))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "이미 답한 제안이거나, 매치가 취소됐거나 모집이 끝났거나, 답장 기한이 지났거나, "
							+ "내 성별 자리가 찼거나, 이미 이 매치에 참가 중이거나, "
							+ "제안받은 뒤 이 매치에 직접 넣은 신청을 호스트가 거절했습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "이미 답장함", value = MatchProposalExamples.PROPOSAL_NOT_PENDING),
									@ExampleObject(name = "매치 취소", value = MatchProposalExamples.MATCH_CANCELED),
									@ExampleObject(name = "매치 확정", value = HostMatchApplicationExamples.MATCH_NOT_RECRUITING),
									@ExampleObject(name = "만료", value = MatchProposalExamples.PROPOSAL_EXPIRED),
									@ExampleObject(name = "모집 마감", value = HostMatchApplicationExamples.MATCH_RECRUITMENT_CLOSED),
									@ExampleObject(name = "자리 없음", value = MatchProposalExamples.RECRUITMENT_FULL),
									@ExampleObject(name = "이미 참가 중", value = MatchProposalExamples.APPLICATION_DUPLICATED),
									@ExampleObject(name = "호스트가 신청을 거절함",
											value = MatchProposalExamples.APPLICATION_REJECTED)
							}))
	})
	ResponseEntity<ApiResponse<MatchProposalAcceptResponse>> accept(
			@Parameter(hidden = true) UserDetails principal, @Parameter(description = "제안 ID") Long proposalId);

	@Operation(summary = "받은 제안 거절",
			description = """
					제안 확인 시트(PLY-03-01)의 [거절하기]에서 씁니다. 제안받은 회원만 할 수 있습니다.

					- 응답 대기 중이고 답장 기한이 지나지 않은 제안만 거절할 수 있습니다.
					- 거절한 뒤에는 답장 기한 `replyDueAt`까지 되돌릴 수 있습니다.
					- 호스트는 거절한 회원에게 같은 매치로 다시 제안할 수 없습니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "거절 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "거절", value = MatchProposalExamples.REJECTED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "없는 제안이거나 내가 받은 제안이 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "받은 제안 아님",
									value = MatchProposalExamples.PROPOSAL_NOT_FOUND))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "이미 수락하거나 거절한 제안이거나, 답장 기한이 지났거나 매치가 취소되어 만료된 제안입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "이미 답장함", value = MatchProposalExamples.PROPOSAL_NOT_PENDING),
									@ExampleObject(name = "만료", value = MatchProposalExamples.PROPOSAL_EXPIRED)
							}))
	})
	ResponseEntity<ApiResponse<MatchProposalResponse>> reject(
			@Parameter(hidden = true) UserDetails principal, @Parameter(description = "제안 ID") Long proposalId);

	@Operation(summary = "거절 되돌리기",
			description = """
					거절한 직후 스낵바(PLY-03-02)의 [취소]에서 씁니다. 제안받은 회원만 할 수 있습니다.

					- 거절한 제안을 응답 대기(`PENDING`)로 되돌립니다. 답장 기한은 처음 제안받았을 때 그대로입니다.
					- 답장 기한 안이고 매치가 모집 중일 때만 되돌릴 수 있습니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "거절 되돌리기 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "거절 되돌리기", value = MatchProposalExamples.REJECTION_CANCELED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "없는 제안이거나 내가 받은 제안이 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "받은 제안 아님",
									value = MatchProposalExamples.PROPOSAL_NOT_FOUND))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "거절한 제안이 아니거나, 답장 기한이 지났거나, 매치의 모집이 끝났습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "거절한 제안 아님", value = MatchProposalExamples.PROPOSAL_NOT_REJECTED),
									@ExampleObject(name = "만료", value = MatchProposalExamples.PROPOSAL_EXPIRED),
									@ExampleObject(name = "모집 중 아님", value = HostMatchApplicationExamples.MATCH_NOT_RECRUITING),
									@ExampleObject(name = "모집 마감", value = HostMatchApplicationExamples.MATCH_RECRUITMENT_CLOSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchProposalResponse>> cancelRejection(
			@Parameter(hidden = true) UserDetails principal, @Parameter(description = "제안 ID") Long proposalId);

	@Operation(summary = "받은 제안 목록",
			description = """
					받은 제안 화면(PLY-01-03)과 소셜 홈의 받은 제안 건수(PLY-01-01)에 씁니다. 건수는 `totalElements`입니다.

					- 응답 대기 중인 제안이 답장 기한이 빠른 순으로 먼저 나오고, 그 아래에 수락, 거절, 만료된 제안이 최근에 처리된 순으로 나옵니다.
					- 답장 기한이 지난 제안은 `proposalStatus`가 `EXPIRED`입니다.
					- 제안 확인 시트(PLY-03-01)의 호스트 정보와 메시지, 랭킹 여부(`match.ranked`)도 이 응답에 있습니다. 나머지 매치 정보는 `match.matchId`로 매치 상세를 조회합니다.
					- 매치 취소 여부는 `match.matchStatus`가 `CANCELED`인지로 구분합니다.
					- 받은 제안이 없거나 결과 범위를 벗어난 페이지면 빈 목록입니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = {
									@ExampleObject(name = "받은 제안", value = MatchProposalExamples.RECEIVED),
									@ExampleObject(name = "제안 없음", value = MatchDiscoveryExamples.EMPTY_LIST)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "페이지 값이 올바르지 않습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class)))
	})
	ResponseEntity<ApiResponse<PageResponse<ReceivedProposalResponse>>> received(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "0부터 시작하는 페이지") @Min(0) @Max(10000) int page,
			@Parameter(description = "페이지당 요청할 최대 항목 수") @Min(1) @Max(50) int size);

	@Operation(summary = "보낸 제안 목록",
			description = """
					보낸 제안 화면(PLY-01-04)과 소셜 홈의 보낸 제안 건수(PLY-01-01)에 씁니다. 건수는 `totalElements`입니다.

					- 최근에 보낸 제안이 먼저 나옵니다.
					- 거절된 제안은 거절한 시각, 만료된 제안은 답장 기한에서 7일이 지나면 목록과 건수에서 빠집니다.
					- 답장 기한이 지난 제안은 `proposalStatus`가 `EXPIRED`입니다.
					- 보낸 제안이 없거나 결과 범위를 벗어난 페이지면 빈 목록입니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = {
									@ExampleObject(name = "보낸 제안", value = MatchProposalExamples.SENT),
									@ExampleObject(name = "제안 없음", value = MatchDiscoveryExamples.EMPTY_LIST)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "페이지 값이 올바르지 않습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class)))
	})
	ResponseEntity<ApiResponse<PageResponse<SentProposalResponse>>> sent(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "0부터 시작하는 페이지") @Min(0) @Max(10000) int page,
			@Parameter(description = "페이지당 요청할 최대 항목 수") @Min(1) @Max(50) int size);
}
