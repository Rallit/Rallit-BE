package com.rallit.domain.match.controller;

import com.rallit.domain.match.controller.swagger.HostMatchSwagger;
import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.dto.response.HostMatchListItemResponse;
import com.rallit.domain.match.dto.response.MatchCancelResponse;
import com.rallit.domain.match.dto.response.MatchConfirmResponse;
import com.rallit.domain.match.dto.response.MatchRecruitmentExtendResponse;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.service.MatchCancellationService;
import com.rallit.domain.match.service.MatchDiscoveryService;
import com.rallit.domain.match.service.MatchFollowUpService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.security.authentication.UserDetails;
import java.util.List;
import lombok.RequiredArgsConstructor;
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
@RequestMapping(value = "/api/v1/host/matches", produces = MediaType.APPLICATION_JSON_VALUE)
public class HostMatchController implements HostMatchSwagger {

	private final MatchDiscoveryService matchDiscoveryService;
	private final MatchCancellationService matchCancellationService;
	private final MatchFollowUpService matchFollowUpService;

	@Override
	@GetMapping
	public ResponseEntity<ApiResponse<PageResponse<HostMatchListItemResponse>>> list(
			@AuthenticationPrincipal UserDetails principal,
			@RequestParam(required = false) List<MatchStatus> statuses,
			@RequestParam(required = false) Long recipientUserId,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return ResponseEntity.ok(ApiResponse.onSuccess(
				matchDiscoveryService.hostedByMe(principal.userId(), statuses, recipientUserId, page, size)));
	}

	@Override
	@PostMapping(value = "/{matchId}/cancel", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ApiResponse<MatchCancelResponse>> cancel(
			@AuthenticationPrincipal UserDetails principal,
			@PathVariable Long matchId,
			@RequestBody MatchCancelRequest request) {
		return ResponseEntity.ok(ApiResponse.onSuccess(
				matchCancellationService.cancelByHost(principal.userId(), matchId, request)));
	}

	@Override
	@PostMapping("/{matchId}/extend-recruitment")
	public ResponseEntity<ApiResponse<MatchRecruitmentExtendResponse>> extendRecruitment(
			@AuthenticationPrincipal UserDetails principal,
			@PathVariable Long matchId) {
		return ResponseEntity.ok(ApiResponse.onSuccess(
				matchFollowUpService.extendRecruitment(principal.userId(), matchId)));
	}

	@Override
	@PostMapping("/{matchId}/confirm")
	public ResponseEntity<ApiResponse<MatchConfirmResponse>> confirm(
			@AuthenticationPrincipal UserDetails principal,
			@PathVariable Long matchId) {
		return ResponseEntity.ok(ApiResponse.onSuccess(
				matchFollowUpService.confirmWithCurrentPlayers(principal.userId(), matchId)));
	}
}
