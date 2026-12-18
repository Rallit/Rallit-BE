package com.rallit.domain.match.controller;

import com.rallit.domain.image.dto.ImageUploadRequest;
import com.rallit.domain.image.dto.ImageUploadResponse;
import com.rallit.domain.match.controller.swagger.ReservationScanSwagger;
import com.rallit.domain.match.dto.request.ReservationScanRequest;
import com.rallit.domain.match.dto.response.ReservationScanResponse;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.service.ReservationScanService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.code.status.SuccessStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ReservationScanController implements ReservationScanSwagger {

	private final ReservationScanService scans;

	@Override
	@PostMapping(value = "/api/v1/host/reservation-scans/uploads", consumes = MediaType.APPLICATION_JSON_VALUE,
			produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ApiResponse<ImageUploadResponse>> initiateUpload(
			@AuthenticationPrincipal UserDetails principal,
			@RequestBody ImageUploadRequest request) {
		requireOnboarding(principal);
		var result = scans.initiateUpload(principal.userId(), request);
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.of(SuccessStatus._CREATED, result));
	}

	@Override
	@PostMapping(value = "/api/v1/host/reservation-scans", consumes = MediaType.APPLICATION_JSON_VALUE,
			produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ApiResponse<ReservationScanResponse>> scan(
			@AuthenticationPrincipal UserDetails principal,
			@RequestBody ReservationScanRequest request) {
		requireOnboarding(principal);
		return ResponseEntity.ok(ApiResponse.onSuccess(scans.scan(principal.userId(), request.uploadId())));
	}

	private static void requireOnboarding(UserDetails principal) {
		if (!principal.onboardingCompleted()) {
			throw new GeneralException(MatchErrorStatus.MATCH_CREATE_ONBOARDING_REQUIRED);
		}
	}
}
