package com.rallit.domain.match.controller;

import com.rallit.domain.match.controller.swagger.MyMatchSwagger;
import com.rallit.domain.match.dto.response.FinishedMatchResponse;
import com.rallit.domain.match.dto.response.PastMatchResponse;
import com.rallit.domain.match.enums.PastMatchFilter;
import com.rallit.domain.match.service.PlayedMatchService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/v1/users/me/matches", produces = MediaType.APPLICATION_JSON_VALUE)
public class MyMatchController implements MyMatchSwagger {

	private final PlayedMatchService playedMatchService;

	@Override
	@GetMapping("/finished")
	public ResponseEntity<ApiResponse<PageResponse<FinishedMatchResponse>>> finished(
			@AuthenticationPrincipal UserDetails principal,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return ResponseEntity.ok(ApiResponse.onSuccess(playedMatchService.finished(principal.userId(), page, size)));
	}

	@Override
	@GetMapping("/past")
	public ResponseEntity<ApiResponse<PageResponse<PastMatchResponse>>> past(
			@AuthenticationPrincipal UserDetails principal,
			@RequestParam(defaultValue = "ALL") PastMatchFilter filter,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return ResponseEntity.ok(ApiResponse.onSuccess(
				playedMatchService.past(principal.userId(), filter, page, size)));
	}
}
