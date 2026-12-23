package com.rallit.domain.match.controller;

import com.rallit.domain.match.controller.swagger.HostMatchSwagger;
import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.dto.response.MatchCancelResponse;
import com.rallit.domain.match.service.MatchCancellationService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/v1/host/matches/{matchId}", produces = MediaType.APPLICATION_JSON_VALUE)
public class HostMatchController implements HostMatchSwagger {

	private final MatchCancellationService matchCancellationService;

	@Override
	@PostMapping(value = "/cancel", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ApiResponse<MatchCancelResponse>> cancel(
			@AuthenticationPrincipal UserDetails principal,
			@PathVariable Long matchId,
			@RequestBody MatchCancelRequest request) {
		return ResponseEntity.ok(ApiResponse.onSuccess(
				matchCancellationService.cancelByHost(principal.userId(), matchId, request)));
	}
}
