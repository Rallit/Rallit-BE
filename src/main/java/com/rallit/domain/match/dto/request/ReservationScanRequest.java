package com.rallit.domain.match.dto.request;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record ReservationScanRequest(
		@Schema(description = "예약 내역 캡처 업로드 발급에서 받은 업로드 ID", requiredMode = Schema.RequiredMode.REQUIRED,
				format = "uuid")
		@NotNull UUID uploadId) {
}
