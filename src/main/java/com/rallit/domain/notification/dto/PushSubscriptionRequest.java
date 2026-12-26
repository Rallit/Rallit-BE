package com.rallit.domain.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PushSubscriptionRequest(
		@Schema(description = "브라우저가 준 구독 주소. Chrome, Firefox, Safari, Edge의 푸시 서버 주소만 받습니다.",
				example = "https://fcm.googleapis.com/fcm/send/abc123")
		@NotNull @Size(max = 2048) @Pattern(regexp = PUSH_SERVICE_URL) String endpoint,
		@NotNull @Valid Keys keys) {

	private static final String PUSH_SERVICE_URL = "https://(?:fcm\\.googleapis\\.com|jmt17\\.google\\.com"
			+ "|updates\\.push\\.services\\.mozilla\\.com|[a-z0-9-]+\\.push\\.apple\\.com"
			+ "|[a-z0-9-]+\\.notify\\.windows\\.com)/(?:[A-Za-z0-9._~!$&'()*+,;=:@/?-]|%[0-9A-Fa-f]{2})++";

	public record Keys(
			@Schema(description = "알림 내용을 암호화할 공개키",
					example = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4")
			@NotNull @Pattern(regexp = "B[A-Za-z0-9_-]{86}=?") String p256dh,
			@Schema(description = "알림 내용을 암호화할 때 함께 쓰는 값", example = "BTBZMqHH6r4Tts7J_aSIgg")
			@NotNull @Pattern(regexp = "[A-Za-z0-9_-]{22}(?:==)?") String auth) {
	}
}
