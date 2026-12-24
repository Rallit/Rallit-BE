package com.rallit.domain.user.controller;

import com.rallit.domain.region.dto.RegionResponse;
import com.rallit.domain.user.controller.swagger.HomeFilterSwagger;
import com.rallit.domain.user.dto.DefaultConditionsRequest;
import com.rallit.domain.user.dto.DefaultConditionsResponse;
import com.rallit.domain.user.dto.SavedTimeRequest;
import com.rallit.domain.user.dto.SavedTimeResponse;
import com.rallit.domain.user.service.HomeFilterService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.code.status.SuccessStatus;
import com.rallit.global.security.authentication.UserDetails;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/users/me")
public class HomeFilterController implements HomeFilterSwagger {
  private final HomeFilterService filters;

  @Override
  @GetMapping("/favorite-areas")
  public ResponseEntity<ApiResponse<List<RegionResponse>>> getFavoriteAreas(
      @AuthenticationPrincipal UserDetails principal) {
    return ResponseEntity.ok(ApiResponse.onSuccess(filters.getFavoriteAreas(principal.userId())));
  }

  @Override
  @PutMapping("/favorite-areas/{areaCode}")
  public ResponseEntity<ApiResponse<RegionResponse>> addFavoriteArea(
      @AuthenticationPrincipal UserDetails principal, @PathVariable String areaCode) {
    return ResponseEntity.ok(
        ApiResponse.onSuccess(filters.addFavoriteArea(principal.userId(), areaCode)));
  }

  @Override
  @DeleteMapping("/favorite-areas/{areaCode}")
  public ResponseEntity<Void> removeFavoriteArea(
      @AuthenticationPrincipal UserDetails principal, @PathVariable String areaCode) {
    filters.removeFavoriteArea(principal.userId(), areaCode);
    return ResponseEntity.noContent().build();
  }

  @Override
  @GetMapping("/saved-times")
  public ResponseEntity<ApiResponse<List<SavedTimeResponse>>> getSavedTimes(
      @AuthenticationPrincipal UserDetails principal) {
    return ResponseEntity.ok(ApiResponse.onSuccess(filters.getSavedTimes(principal.userId())));
  }

  @Override
  @PostMapping("/saved-times")
  public ResponseEntity<ApiResponse<SavedTimeResponse>> addSavedTime(
      @AuthenticationPrincipal UserDetails principal, @RequestBody SavedTimeRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(
        ApiResponse.of(SuccessStatus._CREATED, filters.addSavedTime(principal.userId(), request)));
  }

  @Override
  @DeleteMapping("/saved-times/{savedTimeId}")
  public ResponseEntity<Void> deleteSavedTime(
      @AuthenticationPrincipal UserDetails principal, @PathVariable Long savedTimeId) {
    filters.deleteSavedTime(principal.userId(), savedTimeId);
    return ResponseEntity.noContent().build();
  }

  @Override
  @GetMapping("/default-conditions")
  public ResponseEntity<ApiResponse<DefaultConditionsResponse>> getDefaultConditions(
      @AuthenticationPrincipal UserDetails principal) {
    return ResponseEntity.ok(ApiResponse.onSuccess(filters.getDefaultConditions(principal.userId())));
  }

  @Override
  @PutMapping("/default-conditions")
  public ResponseEntity<ApiResponse<DefaultConditionsResponse>> saveDefaultConditions(
      @AuthenticationPrincipal UserDetails principal, @RequestBody DefaultConditionsRequest request) {
    return ResponseEntity.ok(
        ApiResponse.onSuccess(filters.saveDefaultConditions(principal.userId(), request)));
  }
}
