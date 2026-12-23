package com.rallit.domain.match.dto.request;

import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import io.swagger.v3.oas.annotations.media.Schema;

public record MatchApplicationCancelRequest(
		@Schema(allowableValues = {"SCHEDULE_CONFLICT", "HEALTH_ISSUE", "CHANGE_OF_MIND", "OTHER"})
		MatchApplicationCancelReason reason) {
}
