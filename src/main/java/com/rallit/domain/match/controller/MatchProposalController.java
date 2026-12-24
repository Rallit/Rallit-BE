package com.rallit.domain.match.controller;

import com.rallit.domain.match.controller.swagger.MatchProposalSwagger;
import com.rallit.domain.match.dto.request.MatchProposalCreateRequest;
import com.rallit.domain.match.dto.response.MatchProposalResponse;
import com.rallit.domain.match.service.MatchProposalService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.code.status.SuccessStatus;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/v1", produces = MediaType.APPLICATION_JSON_VALUE)
public class MatchProposalController implements MatchProposalSwagger {

	private final MatchProposalService proposals;

	@Override
	@PostMapping(value = "/proposals", consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ApiResponse<MatchProposalResponse>> propose(
			@AuthenticationPrincipal UserDetails principal, @RequestBody MatchProposalCreateRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.of(SuccessStatus._CREATED,
				proposals.propose(principal.userId(), request)));
	}
}
