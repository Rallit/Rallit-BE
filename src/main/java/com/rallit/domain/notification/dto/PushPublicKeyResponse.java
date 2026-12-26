package com.rallit.domain.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record PushPublicKeyResponse(
		@Schema(description = "`pushManager.subscribe`의 `applicationServerKey`에 그대로 넣는 값") String publicKey) {
}
