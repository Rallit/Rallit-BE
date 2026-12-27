package com.rallit.domain.match.controller;

import com.rallit.domain.match.controller.swagger.AdminPaymentSwagger;
import com.rallit.domain.match.dto.response.AdminPaymentResponse;
import com.rallit.domain.match.dto.response.MatchApplicationPaymentResponse;
import com.rallit.domain.match.service.MatchPaymentService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/v1/admin/payments", produces = MediaType.APPLICATION_JSON_VALUE)
public class AdminPaymentController implements AdminPaymentSwagger {

	private final MatchPaymentService matchPaymentService;

	@Override
	@GetMapping
	public ResponseEntity<ApiResponse<PageResponse<AdminPaymentResponse>>> awaiting(
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return ResponseEntity.ok(ApiResponse.onSuccess(matchPaymentService.awaiting(page, size)));
	}

	@Override
	@PostMapping("/{applicationId}/confirm")
	public ResponseEntity<ApiResponse<MatchApplicationPaymentResponse>> confirm(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long applicationId) {
		return ResponseEntity.ok(ApiResponse.onSuccess(matchPaymentService.confirm(principal.userId(), applicationId)));
	}

	@Override
	@PostMapping("/{applicationId}/reject")
	public ResponseEntity<ApiResponse<MatchApplicationPaymentResponse>> reject(@PathVariable Long applicationId) {
		return ResponseEntity.ok(ApiResponse.onSuccess(matchPaymentService.rejectReport(applicationId)));
	}
}
