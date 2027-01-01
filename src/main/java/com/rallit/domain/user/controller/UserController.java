package com.rallit.domain.user.controller;

import com.rallit.domain.user.controller.swagger.UserSwagger;
import com.rallit.domain.user.dto.AccountResponse;
import com.rallit.domain.user.dto.MatchPreferencesRequest;
import com.rallit.domain.user.dto.NicknameAvailabilityResponse;
import com.rallit.domain.user.dto.OnboardingRequest;
import com.rallit.domain.user.dto.ProfileUpdateRequest;
import com.rallit.domain.user.dto.ProposalSettingRequest;
import com.rallit.domain.user.dto.UserResponse;
import com.rallit.domain.user.service.UserService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/users")
public class UserController implements UserSwagger {
  private final UserService users;

  @Override
  @GetMapping("/me")
  public ResponseEntity<ApiResponse<UserResponse>> me(
      @AuthenticationPrincipal UserDetails principal) {
    return ResponseEntity.ok(ApiResponse.onSuccess(users.getMe(principal.userId())));
  }

  @Override
  @GetMapping("/me/account")
  public ResponseEntity<ApiResponse<AccountResponse>> account(
      @AuthenticationPrincipal UserDetails principal) {
    return ResponseEntity.ok(ApiResponse.onSuccess(users.getAccount(principal.userId())));
  }

  @Override
  @PostMapping("/me/onboarding")
  public ResponseEntity<ApiResponse<UserResponse>> completeOnboarding(
      @AuthenticationPrincipal UserDetails principal, @RequestBody OnboardingRequest request) {
    return ResponseEntity.ok(ApiResponse.onSuccess(users.completeOnboarding(principal.userId(), request)));
  }

  @Override
  @PutMapping("/me/profile")
  public ResponseEntity<ApiResponse<UserResponse>> updateProfile(
      @AuthenticationPrincipal UserDetails principal,
      @RequestBody ProfileUpdateRequest request) {
    return ResponseEntity.ok(
        ApiResponse.onSuccess(users.updateProfile(principal.userId(), request)));
  }

  @Override
  @PutMapping("/me/preferences")
  public ResponseEntity<ApiResponse<UserResponse>> updateMatchPreferences(
      @AuthenticationPrincipal UserDetails principal,
      @RequestBody MatchPreferencesRequest request) {
    return ResponseEntity.ok(
        ApiResponse.onSuccess(users.updateMatchPreferences(principal.userId(), request)));
  }

  @Override
  @PutMapping("/me/proposal-setting")
  public ResponseEntity<ApiResponse<UserResponse>> changeProposalSetting(
      @AuthenticationPrincipal UserDetails principal,
      @RequestBody ProposalSettingRequest request) {
    return ResponseEntity.ok(
        ApiResponse.onSuccess(users.changeProposalSetting(principal.userId(), request)));
  }

  @Override
  @GetMapping("/nickname-availability")
  public ResponseEntity<ApiResponse<NicknameAvailabilityResponse>> checkNickname(
      @AuthenticationPrincipal UserDetails principal,
      @RequestParam String nickname) {
    return ResponseEntity.ok(ApiResponse.onSuccess(users.checkNickname(principal.userId(), nickname)));
  }
}
