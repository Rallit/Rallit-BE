package com.rallit.domain.match.controller.swagger;

import com.rallit.domain.match.dto.request.MatchApplicationCancelRequest;
import com.rallit.domain.match.dto.request.MatchApplicationCreateRequest;
import com.rallit.domain.match.dto.request.MatchApplicationDepositorNameRequest;
import com.rallit.domain.match.dto.request.MatchApplicationPaymentInfoRequest;
import com.rallit.domain.match.dto.response.MatchApplicationCancelResponse;
import com.rallit.domain.match.dto.response.MatchApplicationCreateResponse;
import com.rallit.domain.match.dto.response.MatchApplicationDetailResponse;
import com.rallit.domain.match.dto.response.MatchApplicationPaymentResponse;
import com.rallit.domain.match.dto.response.MyMatchApplicationListItemResponse;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.security.authentication.UserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import org.springframework.http.ResponseEntity;

@Tag(name = "매치 참가 신청")
public interface MatchApplicationSwagger {

	@Operation(
			summary = "매치 참가 신청",
			description = "모집 중인 매치에 참가를 신청합니다. 신청은 호스트 수락 전 PENDING 상태이며 좌석을 점유하지 않습니다. "
					+ "모집 마감이나 최종 마감(경기 시작 2시간 전)이 지나면 신청할 수 없고, 호스트가 거절한 매치에는 다시 신청할 수 없습니다.",
			security = @SecurityRequirement(name = "bearerAuth"))
	ResponseEntity<ApiResponse<MatchApplicationCreateResponse>> apply(
			UserDetails principal,
			Long matchId,
			@Valid MatchApplicationCreateRequest request);

	@Operation(
			summary = "매치 현황 조회",
			description = "진행 중인 참가 신청(PENDING, PAYMENT_PENDING, PAYMENT_REPORTED, CONFIRMED)을 경기 시작 일시 오름차순으로 조회합니다. "
					+ "date(서울 기준)가 없으면 오늘 이후 경기를, date가 있으면 해당 날짜의 경기만 조회합니다. "
					+ "startsAt과 endsAt은 UTC 시각(예: 2026-11-14T05:00:00Z)입니다.",
			security = @SecurityRequirement(name = "bearerAuth"))
	ResponseEntity<ApiResponse<PageResponse<MyMatchApplicationListItemResponse>>> getMyScheduledApplications(
			UserDetails principal,
			LocalDate date,
			@Min(0) @Max(10_000) int page,
			@Min(1) @Max(50) int size);

	@Operation(
			summary = "거절·취소·기한 만료 신청 조회",
			description = "종료된 참가 신청(REJECTED, CANCELED, EXPIRED) 중 끝난 지 7일이 지나지 않은 신청을 "
					+ "끝난 시각(closedAt) 최신순으로 조회합니다. "
					+ "호스트가 매치를 취소해 끝난 신청은 cancelReason이 MATCH_CANCELED입니다. "
					+ "시간이 겹치는 경기 제안을 수락해 자동으로 취소된 신청은 SCHEDULE_CONFLICT입니다. "
					+ "startsAt과 endsAt은 UTC 시각(예: 2026-11-14T05:00:00Z)입니다.",
			security = @SecurityRequirement(name = "bearerAuth"))
	ResponseEntity<ApiResponse<PageResponse<MyMatchApplicationListItemResponse>>> getMyClosedApplications(
			UserDetails principal,
			@Min(0) @Max(10_000) int page,
			@Min(1) @Max(50) int size);

	@Operation(
			summary = "참가 신청 상세 조회",
			description = "본인의 참가 신청 상세를 조회합니다. 상태에 따라 값이 있는 필드만 응답합니다. "
					+ "입금 대기(PAYMENT_PENDING)와 확인 대기(PAYMENT_REPORTED)에는 payment에 보낼 금액, 받는 계좌, 입금 기한이 있고, "
					+ "결제 화면(MCH-03-07)에서 신청자 정보를 입력한 뒤에는 입력한 이름·휴대폰 번호와 입금자명도 있습니다. "
					+ "경기 제안을 수락해 참가한 신청이면 proposedAt에 제안받은 시각이 있고, 이때 acceptedAt은 제안을 수락한 시각입니다. "
					+ "만료(EXPIRED)된 신청이면 expiration에 만료 사유와 만료된 시각이 있고, "
					+ "[입금했어요]를 누른 뒤 만료됐으면 expiration.paymentReportedAt도 있습니다. "
					+ "단, 운영자가 입금 안 됨으로 처리해 만료됐으면(PAYMENT_NOT_RECEIVED) 없습니다. "
					+ "호스트가 매치를 취소했다면 match.cancellation에 호스트가 고른 취소 사유가 있습니다. "
					+ "응답 시각은 UTC 시각(예: 2026-11-14T05:00:00Z)입니다.",
			security = @SecurityRequirement(name = "bearerAuth"))
	ResponseEntity<ApiResponse<MatchApplicationDetailResponse>> getApplication(
			UserDetails principal,
			Long applicationId);

	@Operation(
			summary = "참가 신청 취소",
			description = "진행 중인 본인 신청(PENDING, PAYMENT_PENDING, PAYMENT_REPORTED, CONFIRMED)을 경기 시작 전까지 취소합니다. "
					+ "확인 대기나 참가 확정인 신청을 취소하면 자리가 반환되고, 정원이 차서 확정된 매치는 모집 마감 전이면 다시 모집 중(RECRUITING)이 됩니다. "
					+ "확정된 매치에 자리를 잡은 신청자가 한 명도 남지 않으면 모집 마감 전에는 다시 모집 중이 되고, 마감 뒤에는 매치가 취소(CANCELED)됩니다. "
					+ "경기가 시작된 뒤에는 취소할 수 없습니다(APPLICATION_CANCEL_CLOSED). "
					+ "이미 취소된 신청은 기존 취소 정보를 그대로 반환합니다. "
					+ "MATCH_CANCELED는 매치 취소로 정리된 신청에만 쓰는 값이라 사유로 보낼 수 없습니다(INVALID_CANCEL_REASON).",
			security = @SecurityRequirement(name = "bearerAuth"))
	ResponseEntity<ApiResponse<MatchApplicationCancelResponse>> cancel(
			UserDetails principal,
			Long applicationId,
			MatchApplicationCancelRequest request);

	@Operation(
			summary = "결제 정보 입력 (MCH-03-07 [입금하기])",
			description = "입금 대기(PAYMENT_PENDING)인 본인 신청에 신청자 이름·휴대폰 번호를 저장하고 필수 동의를 받습니다. "
					+ "입금자명은 입력한 이름으로 정해지고, 다시 보내면 이름·휴대폰 번호·입금자명을 새 값으로 바꿉니다. "
					+ "필수 동의 2개(개인정보 수집·이용, 취소·환불 정책)는 모두 true여야 합니다(COMMON400). "
					+ "입금 대기가 아니면 PAYMENT_NOT_PENDING, 입금 기한이 지났으면 PAYMENT_DUE_PASSED입니다.",
			security = @SecurityRequirement(name = "bearerAuth"))
	ResponseEntity<ApiResponse<MatchApplicationPaymentResponse>> submitPaymentInfo(
			UserDetails principal,
			Long applicationId,
			@Valid MatchApplicationPaymentInfoRequest request);

	@Operation(
			summary = "입금자명 수정 (MCH-03-08)",
			description = "송금할 때 통장에 표시되는 이름이 신청자 이름과 다르면 입금자명을 바꿉니다. "
					+ "입금 대기(PAYMENT_PENDING)이고 입금 기한 전일 때만 바꿀 수 있습니다(PAYMENT_NOT_PENDING, PAYMENT_DUE_PASSED). "
					+ "결제 정보를 입력하기 전에는 PAYMENT_INFO_REQUIRED입니다.",
			security = @SecurityRequirement(name = "bearerAuth"))
	ResponseEntity<ApiResponse<MatchApplicationPaymentResponse>> changeDepositorName(
			UserDetails principal,
			Long applicationId,
			@Valid MatchApplicationDepositorNameRequest request);

	@Operation(
			summary = "입금했어요 (MCH-03-08)",
			description = "입금 대기(PAYMENT_PENDING)인 본인 신청을 송금 후 확인 대기(PAYMENT_REPORTED)로 바꾸고 누른 순서대로 자리를 잡습니다. 요청 본문은 없습니다. "
					+ "해당 성별 자리가 이미 찼으면 자리를 잡지 못하고 만료(EXPIRED)됩니다. 이때도 200이므로 status로 구분하고, "
					+ "paymentReportedAt이 남아 전액 환불 대상이 됩니다. "
					+ "입금 기한 전에만 할 수 있습니다(PAYMENT_DUE_PASSED). 입금 대기가 아니면 PAYMENT_NOT_PENDING, "
					+ "결제 정보를 입력하기 전이면 PAYMENT_INFO_REQUIRED입니다. "
					+ "확인 대기는 입금 기한이 지나도 만료되지 않고 운영자 확인을 기다리며, 확인되면 참가 확정(CONFIRMED)됩니다. "
					+ "경기가 시작될 때까지 확인되지 않으면 만료(EXPIRED)됩니다.",
			security = @SecurityRequirement(name = "bearerAuth"))
	ResponseEntity<ApiResponse<MatchApplicationPaymentResponse>> reportPayment(
			UserDetails principal,
			Long applicationId);
}
