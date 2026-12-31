package com.rallit.domain.match.controller;

import com.rallit.domain.match.controller.swagger.MatchProposalSwagger;
import com.rallit.domain.match.dto.request.MatchProposalCreateRequest;
import com.rallit.domain.match.dto.response.MatchProposalAcceptResponse;
import com.rallit.domain.match.dto.response.MatchProposalResponse;
import com.rallit.domain.match.dto.response.ReceivedProposalResponse;
import com.rallit.domain.match.dto.response.SentProposalResponse;
import com.rallit.domain.match.service.MatchProposalAcceptanceService;
import com.rallit.domain.match.service.MatchProposalService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.apiPayload.code.status.SuccessStatus;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/v1", produces = MediaType.APPLICATION_JSON_VALUE)
public class MatchProposalController implements MatchProposalSwagger {

	private final MatchProposalService proposals;
	private final MatchProposalAcceptanceService acceptance;

	@Override
	@PostMapping(value = "/proposals", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ApiResponse<MatchProposalResponse>> propose(
			@AuthenticationPrincipal UserDetails principal, @RequestBody MatchProposalCreateRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.of(SuccessStatus._CREATED,
				proposals.propose(principal.userId(), request)));
	}

	@Override
	@PostMapping("/proposals/{proposalId}/accept")
	public ResponseEntity<ApiResponse<MatchProposalAcceptResponse>> accept(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long proposalId) {
		return ResponseEntity.ok(ApiResponse.onSuccess(acceptance.accept(principal.userId(), proposalId)));
	}

	@Override
	@PostMapping("/proposals/{proposalId}/reject")
	public ResponseEntity<ApiResponse<MatchProposalResponse>> reject(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long proposalId) {
		return ResponseEntity.ok(ApiResponse.onSuccess(proposals.reject(principal.userId(), proposalId)));
	}

	@Override
	@PostMapping("/proposals/{proposalId}/cancel-rejection")
	public ResponseEntity<ApiResponse<MatchProposalResponse>> cancelRejection(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long proposalId) {
		return ResponseEntity.ok(ApiResponse.onSuccess(proposals.cancelRejection(principal.userId(), proposalId)));
	}

	@Override
	@GetMapping("/users/me/proposals/received")
	public ResponseEntity<ApiResponse<PageResponse<ReceivedProposalResponse>>> received(
			@AuthenticationPrincipal UserDetails principal,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return ResponseEntity.ok(ApiResponse.onSuccess(proposals.received(principal.userId(), page, size)));
	}

	@Override
	@GetMapping("/users/me/proposals/sent")
	public ResponseEntity<ApiResponse<PageResponse<SentProposalResponse>>> sent(
			@AuthenticationPrincipal UserDetails principal,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return ResponseEntity.ok(ApiResponse.onSuccess(proposals.sent(principal.userId(), page, size)));
	}
}
