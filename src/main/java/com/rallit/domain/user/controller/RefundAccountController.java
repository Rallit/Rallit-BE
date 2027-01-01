package com.rallit.domain.user.controller;

import com.rallit.domain.user.controller.swagger.RefundAccountSwagger;
import com.rallit.domain.user.dto.RefundAccountRequest;
import com.rallit.domain.user.dto.RefundAccountResponse;
import com.rallit.domain.user.service.RefundAccountService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/users/me/refund-account")
public class RefundAccountController implements RefundAccountSwagger {
  private final RefundAccountService refundAccounts;

  @Override
  @GetMapping
  public ResponseEntity<ApiResponse<RefundAccountResponse>> get(
      @AuthenticationPrincipal UserDetails principal) {
    return ResponseEntity.ok(ApiResponse.onSuccess(refundAccounts.get(principal.userId())));
  }

  @Override
  @PutMapping
  public ResponseEntity<ApiResponse<RefundAccountResponse>> save(
      @AuthenticationPrincipal UserDetails principal, @RequestBody RefundAccountRequest request) {
    return ResponseEntity.ok(
        ApiResponse.onSuccess(refundAccounts.save(principal.userId(), request)));
  }

  @Override
  @DeleteMapping
  public ResponseEntity<Void> delete(@AuthenticationPrincipal UserDetails principal) {
    refundAccounts.delete(principal.userId());
    return ResponseEntity.noContent().build();
  }
}
