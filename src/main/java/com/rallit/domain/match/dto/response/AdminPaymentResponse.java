package com.rallit.domain.match.dto.response;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AdminPaymentResponse(Long applicationId,
		@Schema(description = "PAYMENT_REPORTED 확인 대기, PAYMENT_PENDING 입금 대기",
				allowableValues = {"PAYMENT_REPORTED", "PAYMENT_PENDING"}) MatchApplicationStatus status,
		@Schema(description = "입금자명. 통장 내역의 보낸 분 이름과 맞춰 봅니다. 신청자가 결제 정보를 입력하기 전에는 없습니다.",
				example = "홍길동") String depositorName,
		@Schema(description = "신청자가 입력한 이름", example = "홍길동") String payerName,
		@Schema(description = "신청자가 입력한 휴대폰 번호", example = "01012345678") String payerPhone,
		@Schema(description = "받아야 할 금액(원). 참가비에 수수료 1,000원을 더한 값입니다.", example = "21000") Integer amount,
		Long applicantUserId, String applicantNickname, Long matchId, String courtName, Instant startsAt,
		Instant acceptedAt, Instant paymentDueAt,
		@Schema(description = "[입금했어요]를 누른 시각. 확인 대기일 때만 있습니다.") Instant paymentReportedAt) {

	public static AdminPaymentResponse from(MatchApplication application) {
		Match match = application.getMatch();
		CourtSlot courtSlot = match.getCourtSlot();
		return new AdminPaymentResponse(application.getId(), application.getStatus(), application.getDepositorName(),
				application.getPayerName(), application.getPayerPhone(), match.paymentAmount(), application.getApplicant().getId(), application.getApplicant().getNickname(),
				match.getId(), courtSlot.getCourt().getName(), courtSlot.getStartsAt(), application.getAcceptedAt(),
				application.getPaymentDueAt(), application.getPaymentReportedAt());
	}
}
