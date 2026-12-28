package com.rallit.domain.notification.controller.swagger;

import com.rallit.domain.notification.dto.PushPublicKeyResponse;
import com.rallit.domain.notification.dto.PushSubscriptionRequest;
import com.rallit.domain.notification.dto.PushSubscriptionResponse;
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

@Tag(name = "웹 푸시", description = "화면을 닫아도 오는 알림을 받을 브라우저를 등록하는 API입니다.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
		description = "서비스 Bearer 토큰 누락, 만료 또는 인증 실패",
		content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
				schema = @Schema(implementation = ApiResponse.class),
				examples = @ExampleObject(name = "인증 필요", value = NotificationExamples.UNAUTHORIZED))))
public interface PushSubscriptionSwagger {

	@Operation(summary = "웹 푸시 공개키",
			description = "`pushManager.subscribe`의 `applicationServerKey`에 넣을 값을 줍니다. 서버마다 값이 다르므로 저장해 두지 말고 구독할 때 부릅니다.")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "공개키", value = NotificationExamples.PUBLIC_KEY))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
					description = "서버에 웹 푸시 키가 설정되지 않았습니다. 알림 권한을 묻지 않습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "사용할 수 없음", value = NotificationExamples.WEB_PUSH_UNAVAILABLE)))
	})
	ResponseEntity<ApiResponse<PushPublicKeyResponse>> getPublicKey();

	@Operation(summary = "웹 푸시 구독 등록",
			description = """
					이 브라우저로 알림을 받게 합니다. `pushManager.subscribe`나 `getSubscription`이 준 값을 `JSON.stringify`로 그대로 보냅니다.

					- 알림 권한이 허용돼 있으면 **로그인한 뒤와 앱을 열 때마다** 부릅니다. 같은 구독을 다시 보내도 하나만 남습니다.
					- 한 브라우저는 마지막에 등록한 회원의 알림만 받습니다.
					- 회원마다 최근에 등록한 브라우저 10개까지 받습니다.
					- 권한 요청은 사용자가 버튼을 눌렀을 때만 할 수 있습니다. 아이폰과 아이패드는 iOS 16.4부터, 홈 화면에 추가한 앱에서만 됩니다.

					알림이 생기면 서비스 워커의 `push` 이벤트로 아래 JSON이 옵니다. `type`별로 이동할 화면은 [알림 목록]의 표와 같습니다. `category`는 오지 않으므로 `MATCH_REMINDER`는 `applicationId`가 있으면 참가자, null이면 호스트로 봅니다.

					```json
					{"notificationId": 305, "type": "APPLICATION_RECEIVED", "title": "테니스초보님이 매치를 신청했어요", "body": "12.23(수) 14시 · 장충 테니스장", "matchId": 42, "applicationId": 88, "proposalId": null}
					```

					- 같은 알림이 드물게 두 번 올 수 있어 `showNotification`의 `tag`에 `notificationId`를 넣습니다.
					- 기기가 하루 넘게 꺼져 있으면 그동안의 푸시는 오지 않습니다. 경기 예정은 그날 자정이나 경기 시작 중 이른 시각까지, 인원 미달, 답장 기한 지남, 수락 기한이나 입금 기한이 지난 신청 만료는 경기 시작까지만 기다립니다. 알림 목록에는 남아 있습니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "등록 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "등록", value = NotificationExamples.SUBSCRIBED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "구독 값이 빠졌거나, 브라우저의 푸시 서버 주소가 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "잘못된 입력", value = NotificationExamples.BAD_REQUEST))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
					description = "서버에 웹 푸시 키가 설정되지 않았습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "사용할 수 없음", value = NotificationExamples.WEB_PUSH_UNAVAILABLE)))
	})
	ResponseEntity<ApiResponse<PushSubscriptionResponse>> register(
			@Parameter(hidden = true) UserDetails principal, @Valid PushSubscriptionRequest request);

	@Operation(summary = "웹 푸시 구독 해제",
			description = """
					이 브라우저로 알림을 그만 받습니다. **로그아웃할 때 브라우저의 `subscription.unsubscribe()`를 먼저** 부르고 이 API를 부릅니다. 브라우저에서 해제하면 이 API가 실패해도 알림이 오지 않습니다. 둘 다 부르지 않으면 로그아웃한 뒤에도 알림이 옵니다.

					이미 해제했거나 다른 회원의 구독이어도 204입니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "해제 성공",
					content = @Content),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "구독 ID가 숫자가 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "잘못된 입력", value = NotificationExamples.BAD_REQUEST)))
	})
	ResponseEntity<Void> delete(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "등록할 때 받은 구독 ID") Long subscriptionId);
}
