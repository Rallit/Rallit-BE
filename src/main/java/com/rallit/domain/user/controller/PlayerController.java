package com.rallit.domain.user.controller;

import com.rallit.domain.match.dto.response.MatchListItemResponse;
import com.rallit.domain.user.controller.swagger.PlayerSwagger;
import com.rallit.domain.user.dto.PlayerResponse;
import com.rallit.domain.user.dto.PublicProfileResponse;
import com.rallit.domain.user.dto.RecentPlayerResponse;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import com.rallit.domain.user.exception.UserErrorStatus;
import com.rallit.domain.user.service.PlayerService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.security.authentication.UserDetails;
import java.math.BigDecimal;
import java.util.List;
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
@RequestMapping("/api/v1/users")
public class PlayerController implements PlayerSwagger {
  private final PlayerService players;

  @Override
  @GetMapping("/players")
  public ResponseEntity<ApiResponse<PageResponse<PlayerResponse>>> list(
      @AuthenticationPrincipal UserDetails principal,
      @RequestParam(required = false) BigDecimal minNtrp,
      @RequestParam(required = false) BigDecimal maxNtrp,
      @RequestParam(required = false) List<String> areaCodes,
      @RequestParam(required = false) List<PreferredTimeSlot> timeSlots,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    requireOnboarding(principal);
    return ResponseEntity.ok(ApiResponse.onSuccess(
        players.list(principal.userId(), minNtrp, maxNtrp, areaCodes, timeSlots, page, size)));
  }

  @Override
  @GetMapping(value = "/players/recent", produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<ApiResponse<List<RecentPlayerResponse>>> recent(
      @AuthenticationPrincipal UserDetails principal) {
    requireOnboarding(principal);
    return ResponseEntity.ok(ApiResponse.onSuccess(players.recent(principal.userId())));
  }

  @Override
  @GetMapping("/{userId}/profile")
  public ResponseEntity<ApiResponse<PublicProfileResponse>> profile(
      @AuthenticationPrincipal UserDetails principal, @PathVariable Long userId) {
    requireOnboarding(principal);
    return ResponseEntity.ok(ApiResponse.onSuccess(players.profile(principal.userId(), userId)));
  }

  @Override
  @GetMapping(value = "/{userId}/hosted-matches", produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<ApiResponse<PageResponse<MatchListItemResponse>>> hostedMatches(
      @AuthenticationPrincipal UserDetails principal,
      @PathVariable Long userId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    requireOnboarding(principal);
    return ResponseEntity.ok(ApiResponse.onSuccess(players.hostedMatches(userId, page, size)));
  }

  private void requireOnboarding(UserDetails principal) {
    if (!principal.onboardingCompleted()) {
      throw new GeneralException(UserErrorStatus.ONBOARDING_REQUIRED);
    }
  }
}
