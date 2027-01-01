package com.rallit.domain.match.dto.response;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MatchApplicationPaymentResponse(Long applicationId,
		@Schema(description = "PAYMENT_PENDING 입금 대기, PAYMENT_REPORTED 확인 대기, CONFIRMED 참가 확정, EXPIRED 만료",
				allowableValues = {"PAYMENT_PENDING", "PAYMENT_REPORTED", "CONFIRMED", "EXPIRED"})
		MatchApplicationStatus status,
		@Schema(description = "입금자명. 결제 화면에서 신청자 정보를 입력하기 전에는 없습니다.", example = "홍길동")
		String depositorName,
		@Schema(description = "입금 기한") Instant paymentDueAt,
		@Schema(description = "[입금했어요]를 누른 시각. 확인 대기·참가 확정이거나 자리가 차서 만료됐을 때 있습니다.") Instant paymentReportedAt,
		@Schema(description = "운영자가 입금을 확인한 시각. 참가 확정일 때만 있습니다.") Instant paymentConfirmedAt) {

	public static MatchApplicationPaymentResponse from(MatchApplication application) {
		return new MatchApplicationPaymentResponse(application.getId(), application.getStatus(),
				application.getDepositorName(), application.getPaymentDueAt(), application.getPaymentReportedAt(), application.getPaymentConfirmedAt());
	}
}
