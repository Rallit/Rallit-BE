package com.rallit.domain.match.controller;

import com.rallit.domain.match.controller.swagger.MatchResultSwagger;
import com.rallit.domain.match.dto.request.MatchGameRequest;
import com.rallit.domain.match.dto.request.MatchResultReportRequest;
import com.rallit.domain.match.dto.response.MatchResultResponse;
import com.rallit.domain.match.service.MatchResultService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.code.status.SuccessStatus;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/v1/matches/{matchId}/result", produces = MediaType.APPLICATION_JSON_VALUE)
public class MatchResultController implements MatchResultSwagger {

	private final MatchResultService matchResultService;

	@Override
	@GetMapping
	public ResponseEntity<ApiResponse<MatchResultResponse>> find(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long matchId) {
		return ResponseEntity.ok(ApiResponse.onSuccess(matchResultService.find(principal.userId(), matchId)));
	}

	@Override
	@PostMapping(value = "/games", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ApiResponse<MatchResultResponse>> addGame(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long matchId,
			@RequestBody MatchGameRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.of(SuccessStatus._CREATED,
				matchResultService.addGame(principal.userId(), matchId, request)));
	}

	@Override
	@PutMapping(value = "/games/{gameId}", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ApiResponse<MatchResultResponse>> editGame(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long matchId, @PathVariable Long gameId,
			@RequestParam long version, @RequestBody MatchGameRequest request) {
		return ResponseEntity.ok(ApiResponse.onSuccess(
				matchResultService.editGame(principal.userId(), matchId, gameId, version, request)));
	}

	@Override
	@DeleteMapping("/games/{gameId}")
	public ResponseEntity<ApiResponse<MatchResultResponse>> deleteGame(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long matchId, @PathVariable Long gameId,
			@RequestParam long version) {
		return ResponseEntity.ok(ApiResponse.onSuccess(
				matchResultService.deleteGame(principal.userId(), matchId, gameId, version)));
	}

	@Override
	@PutMapping("/attendances/{userId}")
	public ResponseEntity<ApiResponse<MatchResultResponse>> markAttendance(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long matchId, @PathVariable Long userId) {
		return ResponseEntity.ok(ApiResponse.onSuccess(
				matchResultService.markAttendance(principal.userId(), matchId, userId)));
	}

	@Override
	@DeleteMapping("/attendances/{userId}")
	public ResponseEntity<ApiResponse<MatchResultResponse>> unmarkAttendance(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long matchId, @PathVariable Long userId) {
		return ResponseEntity.ok(ApiResponse.onSuccess(
				matchResultService.unmarkAttendance(principal.userId(), matchId, userId)));
	}

	@Override
	@PostMapping(value = "/reports", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ApiResponse<MatchResultResponse>> report(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long matchId,
			@RequestBody MatchResultReportRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.of(SuccessStatus._CREATED,
				matchResultService.report(principal.userId(), matchId, request)));
	}
}
