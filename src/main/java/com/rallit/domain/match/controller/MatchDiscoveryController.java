package com.rallit.domain.match.controller;

import com.rallit.domain.match.controller.swagger.MatchDiscoverySwagger;
import com.rallit.domain.match.dto.request.MatchListFilter;
import com.rallit.domain.match.dto.response.MatchDetailResponse;
import com.rallit.domain.match.dto.response.MatchListItemResponse;
import com.rallit.domain.match.enums.MatchSort;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.service.MatchDiscoveryService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.security.authentication.UserDetails;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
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
@RequestMapping(value = "/api/v1/matches", produces = MediaType.APPLICATION_JSON_VALUE)
public class MatchDiscoveryController implements MatchDiscoverySwagger {

	private final MatchDiscoveryService discovery;

	@Override
	@GetMapping
	public ResponseEntity<ApiResponse<PageResponse<MatchListItemResponse>>> list(
			@AuthenticationPrincipal UserDetails principal,
			@RequestParam(defaultValue = "RECOMMENDED") MatchSort sort,
			@RequestParam(required = false) List<String> dates,
			@RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime startTimeFrom,
			@RequestParam(required = false) String startTimeTo,
			@RequestParam(required = false) List<MatchType> matchTypes,
			@RequestParam(required = false) List<String> areaCodes,
			@RequestParam(required = false) BigDecimal minNtrp,
			@RequestParam(required = false) BigDecimal maxNtrp,
			@RequestParam(defaultValue = "false") boolean sameGenderOnly,
			@RequestParam(defaultValue = "false") boolean applicableOnly,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		requireOnboarding(principal);
		var filter = MatchListFilter.of(dates, startTimeFrom, startTimeTo, matchTypes, areaCodes, minNtrp,
				maxNtrp, sameGenderOnly, applicableOnly);
		return ResponseEntity.ok(ApiResponse.onSuccess(discovery.list(principal.userId(), filter, sort, page, size)));
	}

	@Override
	@GetMapping("/{matchId}")
	public ResponseEntity<ApiResponse<MatchDetailResponse>> detail(
			@AuthenticationPrincipal UserDetails principal,
			@PathVariable Long matchId) {
		requireOnboarding(principal);
		return ResponseEntity.ok(ApiResponse.onSuccess(discovery.detail(matchId, principal.userId())));
	}

	private void requireOnboarding(UserDetails principal) {
		if (!principal.onboardingCompleted()) {
			throw new GeneralException(MatchErrorStatus.MATCH_ONBOARDING_REQUIRED);
		}
	}
}
