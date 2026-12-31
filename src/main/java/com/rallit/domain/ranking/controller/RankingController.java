package com.rallit.domain.ranking.controller;

import com.rallit.domain.ranking.controller.swagger.RankingSwagger;
import com.rallit.domain.ranking.dto.PreviousRankingResponse;
import com.rallit.domain.ranking.dto.RankingResponse;
import com.rallit.domain.ranking.dto.RankingSummaryResponse;
import com.rallit.domain.ranking.enums.RankingPeriod;
import com.rallit.domain.ranking.enums.RankingSort;
import com.rallit.domain.ranking.service.RankingService;
import com.rallit.domain.user.exception.UserErrorStatus;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/v1/rankings", produces = MediaType.APPLICATION_JSON_VALUE)
public class RankingController implements RankingSwagger {

	private final RankingService rankings;

	@Override
	@GetMapping
	public ResponseEntity<ApiResponse<RankingResponse>> list(
			@AuthenticationPrincipal UserDetails principal,
			@RequestParam(defaultValue = "MONTH") RankingPeriod period,
			@RequestParam(defaultValue = "POINTS") RankingSort sort,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		requireOnboarding(principal);
		return ResponseEntity.ok(ApiResponse.onSuccess(
				rankings.list(principal.userId(), period, sort, page, size)));
	}

	@Override
	@GetMapping("/me")
	public ResponseEntity<ApiResponse<RankingSummaryResponse>> mine(
			@AuthenticationPrincipal UserDetails principal,
			@RequestParam(defaultValue = "MONTH") RankingPeriod period) {
		requireOnboarding(principal);
		return ResponseEntity.ok(ApiResponse.onSuccess(rankings.summary(principal.userId(), period)));
	}

	@Override
	@GetMapping("/previous")
	public ResponseEntity<ApiResponse<PreviousRankingResponse>> previous(
			@AuthenticationPrincipal UserDetails principal,
			@RequestParam(defaultValue = "WEEK") RankingPeriod period) {
		requireOnboarding(principal);
		return ResponseEntity.ok(ApiResponse.onSuccess(rankings.previous(principal.userId(), period)));
	}

	@Override
	@GetMapping("/{userId}")
	public ResponseEntity<ApiResponse<RankingSummaryResponse>> player(
			@AuthenticationPrincipal UserDetails principal,
			@PathVariable Long userId,
			@RequestParam(defaultValue = "MONTH") RankingPeriod period) {
		requireOnboarding(principal);
		return ResponseEntity.ok(ApiResponse.onSuccess(rankings.player(userId, period)));
	}

	private void requireOnboarding(UserDetails principal) {
		if (!principal.onboardingCompleted()) {
			throw new GeneralException(UserErrorStatus.ONBOARDING_REQUIRED);
		}
	}
}
