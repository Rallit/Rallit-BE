package com.rallit.domain.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record PushSubscriptionResponse(
		@Schema(description = "구독 해제에 쓰는 ID") Long subscriptionId) {
}
