package com.rallit.domain.notification.controller.swagger;

import com.rallit.domain.notification.dto.NotificationResponse;
import com.rallit.domain.notification.enums.NotificationCategory;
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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "알림", description = "홈의 종 버튼으로 여는 알림 화면의 API입니다.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
		description = "서비스 Bearer 토큰 누락, 만료 또는 인증 실패",
		content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
				schema = @Schema(implementation = ApiResponse.class),
				examples = @ExampleObject(name = "인증 필요", value = NotificationExamples.UNAUTHORIZED))))
public interface NotificationSwagger {

	@Operation(summary = "알림 목록",
			description = """
					알림 화면(HOME-05-01)에 씁니다. 최근에 생긴 알림이 먼저 나옵니다.

					- [참가 매치]는 `PARTICIPATING`, [내가 연 매치]는 `HOSTING`, [추천 매치]는 `RECOMMENDED`를 `category`로 보냅니다. [전체보기]는 보내지 않습니다.
					- [읽지않음]을 켜면 `unreadOnly=true`를 보냅니다. 이때 알림을 읽으면 목록에서 빠져 다음 페이지가 밀리므로, 읽은 뒤에는 첫 페이지부터 다시 부릅니다.
					- 서울 날짜로 30일 전에 생긴 알림까지 나옵니다.
					- 제안 도착 알림은 제안이 만료되면 목록에서 빠집니다. 수락하거나 거절한 제안의 도착 알림은 그대로 나옵니다.
					- 추천 매치 알림은 아직 만들지 않아 `RECOMMENDED`는 항상 빈 목록입니다.
					- `profileImageUrl`은 내가 호스트면 신청하거나 제안받은 회원, 아니면 호스트의 사진입니다. 호스트가 받는 경기 예정, 인원 미달, 경기 2시간 전 자동 진행·종료, 경기 결과 입력은 상대가 한 명이 아니라 null입니다.
					- 경기 예정, 답장 기한 지남, 인원 미달, 경기 결과 입력, 입금 기한 3시간 전, 기한이 지나 생긴 신청 만료, 경기 2시간 전 자동 진행·종료는 시간이 되면 생깁니다. 서버가 1분마다 확인하므로 보통 1분 안에 생깁니다.

					| `type` | 받는 사람 | 누르면 이동할 화면 | 쓰는 값 |
					| --- | --- | --- | --- |
					| `APPLICATION_RECEIVED` 신청 도착 | 호스트 | 신청자 관리(MCH-02-01) | `matchId` |
					| `PARTICIPATION_CANCELED` 참가 취소(확인 대기·참가 확정), 확정된 매치의 입금 안 됨 | 호스트 | 신청자 관리(MCH-02-01) | `matchId` |
					| `APPLICATION_ACCEPTED` 신청 수락 | 신청자 | 신청 상세(MCH-03-02) | `applicationId` |
					| `APPLICATION_REJECTED` 신청 거절 | 신청자 | 신청 상세 | `applicationId` |
					| `APPLICATION_EXPIRED` 신청 만료(수락·입금 기한 지남, 경기 시작 전 입금 미확인, 입금 안 됨, 자리 마감, 지금 인원으로 진행) | 신청자 | 신청 상세 | `applicationId` |
					| `PAYMENT_DUE_SOON` 입금 기한 3시간 전(수락할 때 3시간 이하로 남았거나 자리가 찼으면 보내지 않음) | 입금 대기 신청자 | 입금 안내(MCH-03-08) | `applicationId` |
					| `PARTICIPATION_CONFIRMED` 입금 확인(참가 확정) | 신청자 | 참가 확정(MCH-03-05) | `applicationId` |
					| `MATCH_CONFIRMED` 매치 확정 | 확정된 참가자 | 신청 상세 | `applicationId` |
					| `MATCH_CONFIRMED` 경기 2시간 전 자동 진행 | 호스트(`category`가 `HOSTING`) | 신청자 관리(MCH-02-01) | `matchId` |
					| `MATCH_CANCELED` 매치 취소 | 확정된 참가자, 수락을 기다리던 신청자 | 취소된 매치의 신청 상세(MCH-04-05) | `applicationId` |
					| `MATCH_CANCELED` 경기 2시간 전 자동 종료, 모집 마감 뒤 남은 참가자 없음 | 호스트(`category`가 `HOSTING`) | 신청자 관리(MCH-02-01) | `matchId` |
					| `MATCH_REMINDER` 경기 예정(전날 18시, 시작 3시간 전) | 확정된 참가자(`category`가 `PARTICIPATING`) | 참가 확정(MCH-03-05) | `applicationId` |
					| `MATCH_REMINDER` 경기 예정(전날 18시, 시작 3시간 전) | 호스트(`category`가 `HOSTING`) | 신청자 관리(MCH-02-01) | `matchId` |
					| `MATCH_UNDER_CAPACITY` 인원 미달(시작 4시간 전) | 호스트 | 신청자 관리. `recruitment.underCapacityFollowUpRequired`가 `true`면 인원 미달(MCH-02-06), 모집을 연장했으면 `false`라 MCH-02-01 | `matchId` |
					| `MATCH_RESULT_REMINDER` 경기 결과 입력(확정 24시간 전에도 게임 기록이 없음) | 호스트와 확정된 참가자 | 경기 결과 입력(MCH-05-01) | `matchId` |
					| `PROPOSAL_RECEIVED` 제안 도착 | 제안받은 회원 | 받은 제안(PLY-03-01) | `proposalId` |
					| `PROPOSAL_ACCEPTED` 제안 수락 | 제안을 보낸 호스트 | 보낸 제안(PLY-01-04) | `proposalId` |
					| `PROPOSAL_REJECTED` 제안 거절 | 제안을 보낸 호스트 | 보낸 제안(PLY-01-04) | `proposalId` |
					| `PROPOSAL_EXPIRED` 답장 기한 지남 | 제안을 보낸 호스트 | 보낸 제안(PLY-01-04) | `proposalId` |

					`type`은 앞으로 늘어납니다. 모르는 값이 오면 `title`과 `body`만 보여 주고 이동하지 않습니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = {
									@ExampleObject(name = "알림 목록", value = NotificationExamples.LIST),
									@ExampleObject(name = "알림 없음", value = NotificationExamples.EMPTY)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "분류, 읽지않음 또는 페이지 값이 올바르지 않습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "잘못된 입력", value = NotificationExamples.BAD_REQUEST)))
	})
	ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> list(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "분류. 보내지 않으면 전체") NotificationCategory category,
			@Parameter(description = "읽지 않은 알림만 볼지 여부") boolean unreadOnly,
			@Parameter(description = "0부터 시작하는 페이지") @Min(0) @Max(10000) int page,
			@Parameter(description = "페이지당 요청할 최대 항목 수") @Min(1) @Max(50) int size);

	@Operation(summary = "알림 읽음 처리",
			description = "알림 화면(HOME-05-01)에서 알림을 누를 때 씁니다. 이미 읽은 알림이어도 200입니다.")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "읽음 처리 성공",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "읽음", value = NotificationExamples.READ))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "알림 ID가 숫자가 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "잘못된 입력", value = NotificationExamples.BAD_REQUEST))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "없는 알림이거나 다른 회원의 알림입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "알림 없음", value = NotificationExamples.NOT_FOUND)))
	})
	ResponseEntity<ApiResponse<Void>> read(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "알림 ID") Long notificationId);
}
