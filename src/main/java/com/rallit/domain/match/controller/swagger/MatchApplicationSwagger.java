package com.rallit.domain.match.controller.swagger;

import com.rallit.domain.match.dto.request.MatchApplicationCancelRequest;
import com.rallit.domain.match.dto.request.MatchApplicationCreateRequest;
import com.rallit.domain.match.dto.response.MatchApplicationCancelResponse;
import com.rallit.domain.match.dto.response.MatchApplicationCreateResponse;
import com.rallit.domain.match.dto.response.MatchApplicationDetailResponse;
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
					+ "모집 마감이나 최종 마감(경기 시작 1시간 전)이 지나면 신청할 수 없고, 호스트가 거절한 매치에는 다시 신청할 수 없습니다. "
					+ "홈에 공개하지 않은 경기 제안용 매치에는 제안받은 회원도 신청할 수 없습니다. "
					+ "모집 마감, 정원 마감처럼 다른 사유가 있으면 그 사유를, 없으면 PROPOSAL_ONLY(403)를 줍니다. "
					+ "호스트와 제안받은 회원을 뺀 나머지 회원에게는 항상 MATCH_NOT_FOUND(404)입니다.",
			security = @SecurityRequirement(name = "bearerAuth"))
	ResponseEntity<ApiResponse<MatchApplicationCreateResponse>> apply(
			UserDetails principal,
			Long matchId,
			@Valid MatchApplicationCreateRequest request);

	@Operation(
			summary = "매치 현황 조회",
			description = "진행 중인 참가 신청(PENDING, CONFIRMED)을 경기 시작 일시 오름차순으로 조회합니다. "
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
			description = "종료된 참가 신청(REJECTED, CANCELED, EXPIRED)을 최근 처리순으로 조회합니다. "
					+ "호스트가 매치를 취소해 끝난 신청은 cancelReason이 MATCH_CANCELED입니다. "
					+ "startsAt과 endsAt은 UTC 시각(예: 2026-11-14T05:00:00Z)입니다.",
			security = @SecurityRequirement(name = "bearerAuth"))
	ResponseEntity<ApiResponse<PageResponse<MyMatchApplicationListItemResponse>>> getMyClosedApplications(
			UserDetails principal,
			@Min(0) @Max(10_000) int page,
			@Min(1) @Max(50) int size);

	@Operation(
			summary = "참가 신청 상세 조회",
			description = "본인의 참가 신청 상세를 조회합니다. 상태에 따라 값이 있는 필드만 응답합니다. "
					+ "호스트가 매치를 취소했다면 match.cancellation에 호스트가 고른 취소 사유가 있습니다. "
					+ "응답 시각은 UTC 시각(예: 2026-11-14T05:00:00Z)입니다.",
			security = @SecurityRequirement(name = "bearerAuth"))
	ResponseEntity<ApiResponse<MatchApplicationDetailResponse>> getApplication(
			UserDetails principal,
			Long applicationId);

	@Operation(
			summary = "참가 신청 취소",
			description = "진행 중인 본인 신청(PENDING, CONFIRMED)을 경기 시작 전까지 취소합니다. 참가 확정된 신청을 취소하면 자리가 반환됩니다. "
					+ "경기가 시작된 뒤에는 취소할 수 없습니다(APPLICATION_CANCEL_CLOSED). "
					+ "이미 취소된 신청은 기존 취소 정보를 그대로 반환합니다. "
					+ "MATCH_CANCELED는 매치 취소로 정리된 신청에만 쓰는 값이라 사유로 보낼 수 없습니다(INVALID_CANCEL_REASON).",
			security = @SecurityRequirement(name = "bearerAuth"))
	ResponseEntity<ApiResponse<MatchApplicationCancelResponse>> cancel(
			UserDetails principal,
			Long applicationId,
			MatchApplicationCancelRequest request);
}
