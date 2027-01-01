package com.rallit.domain.match.controller.swagger;

import com.rallit.domain.match.dto.response.AdminPaymentResponse;
import com.rallit.domain.match.dto.response.MatchApplicationPaymentResponse;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.security.authentication.UserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;

@SecurityRequirement(name = "bearerAuth")
public interface AdminPaymentSwagger {

	@Operation(
			summary = "입금 확인 대기 목록",
			description = "호스트가 수락해 입금을 기다리는 신청 목록입니다. 확인 대기(PAYMENT_REPORTED)가 [입금했어요]를 누른 순으로 먼저 나오고, "
					+ "그 아래에 입금 대기(PAYMENT_PENDING)가 입금 기한이 빠른 순으로 나옵니다. "
					+ "통장 내역의 보낸 분 이름과 금액을 depositorName, amount와 맞춰 봅니다. "
					+ "부를 때마다 운영자가 목록에 나온 신청자의 정보를 조회했다는 기록이 남습니다.")
	ResponseEntity<ApiResponse<PageResponse<AdminPaymentResponse>>> awaiting(
			@Parameter(hidden = true) UserDetails principal,
			HttpServletRequest request,
			@Min(0) @Max(10_000) int page,
			@Min(1) @Max(50) int size);

	@Operation(
			summary = "입금 확인",
			description = "통장에서 입금을 확인한 신청을 참가 확정(CONFIRMED)합니다. 확인 대기와 입금 대기 모두 확인할 수 있습니다. "
					+ "입금 대기는 입금 기한 전에만 확인할 수 있고, 지났으면 PAYMENT_DUE_PASSED입니다. "
					+ "확인 대기는 이미 자리를 잡아 정원과 상관없이 확인할 수 있고, 입금 대기는 해당 성별 자리가 찼으면 SEAT_UNAVAILABLE입니다. "
					+ "매치가 지금 인원으로 확정된 뒤에도 확인할 수 있습니다. 매치가 취소됐으면 PAYMENT_NOT_AWAITING, 경기가 시작됐으면 PAYMENT_CONFIRM_CLOSED입니다. "
					+ "해당 성별 정원이 모두 참가 확정되면 같은 성별의 남은 신청·입금 대기를 만료(EXPIRED)합니다. "
					+ "남녀 정원이 모두 참가 확정되면 매치가 확정(CONFIRMED)되고 참가자에게 매치 확정 알림이 갑니다.")
	ResponseEntity<ApiResponse<MatchApplicationPaymentResponse>> confirm(
			@Parameter(hidden = true) UserDetails principal,
			HttpServletRequest request,
			@Parameter(description = "신청 ID") Long applicationId);

	@Operation(
			summary = "입금 안 됨",
			description = "[입금했어요]를 눌렀지만 통장에 입금이 없는 확인 대기 신청을 되돌리고 자리를 바로 다시 엽니다. "
					+ "매치가 모집 중이고 입금 기한이 남았으면 입금 대기(PAYMENT_PENDING)로, 아니면 만료(EXPIRED)로 바뀝니다. "
					+ "확정된 매치는 자리를 잡은 신청자가 남아 있으면 그대로 진행하고 호스트에게 알립니다. 한 명도 남지 않으면 모집 마감 전에는 다시 모집 중(RECRUITING)이 되고, 마감 뒤에는 취소(CANCELED)됩니다. "
					+ "확인 대기가 아니면 PAYMENT_NOT_REPORTED입니다. "
					+ "경기가 시작됐으면 PAYMENT_REJECT_CLOSED이고, 확인 대기와 [입금했어요]를 누른 시각이 그대로 남습니다.")
	ResponseEntity<ApiResponse<MatchApplicationPaymentResponse>> reject(
			@Parameter(hidden = true) UserDetails principal,
			HttpServletRequest request,
			@Parameter(description = "신청 ID") Long applicationId);
}
