package com.rallit.domain.user.controller;

import com.rallit.domain.ranking.dto.FavoritePlayerResponse;
import com.rallit.domain.ranking.service.RankingService;
import com.rallit.domain.user.controller.swagger.FavoritePlayerSwagger;
import com.rallit.domain.user.exception.UserErrorStatus;
import com.rallit.domain.user.service.FavoritePlayerService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/users/me/favorite-players")
public class FavoritePlayerController implements FavoritePlayerSwagger {
  private final FavoritePlayerService favorites;
  private final RankingService rankings;

  @Override
  @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<ApiResponse<PageResponse<FavoritePlayerResponse>>> list(
      @AuthenticationPrincipal UserDetails principal,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    requireOnboarding(principal);
    return ResponseEntity.ok(
        ApiResponse.onSuccess(rankings.favorites(principal.userId(), page, size)));
  }

  @Override
  @PutMapping("/{userId}")
  public ResponseEntity<ApiResponse<Void>> add(
      @AuthenticationPrincipal UserDetails principal, @PathVariable Long userId) {
    requireOnboarding(principal);
    favorites.add(principal.userId(), userId);
    return ResponseEntity.ok(ApiResponse.onSuccess(null));
  }

  @Override
  @DeleteMapping("/{userId}")
  public ResponseEntity<Void> remove(
      @AuthenticationPrincipal UserDetails principal, @PathVariable Long userId) {
    requireOnboarding(principal);
    favorites.remove(principal.userId(), userId);
    return ResponseEntity.noContent().build();
  }

  private void requireOnboarding(UserDetails principal) {
    if (!principal.onboardingCompleted()) {
      throw new GeneralException(UserErrorStatus.ONBOARDING_REQUIRED);
    }
  }
}
