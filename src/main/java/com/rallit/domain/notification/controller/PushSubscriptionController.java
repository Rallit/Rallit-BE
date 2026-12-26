package com.rallit.domain.notification.controller;

import com.rallit.domain.notification.controller.swagger.PushSubscriptionSwagger;
import com.rallit.domain.notification.dto.PushPublicKeyResponse;
import com.rallit.domain.notification.dto.PushSubscriptionRequest;
import com.rallit.domain.notification.dto.PushSubscriptionResponse;
import com.rallit.domain.notification.service.PushSubscriptionService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class PushSubscriptionController implements PushSubscriptionSwagger {

	private final PushSubscriptionService subscriptions;

	@Override
	@GetMapping("/web-push/public-key")
	public ResponseEntity<ApiResponse<PushPublicKeyResponse>> getPublicKey() {
		return ResponseEntity.ok(ApiResponse.onSuccess(subscriptions.getPublicKey()));
	}

	@Override
	@PutMapping("/users/me/push-subscriptions")
	public ResponseEntity<ApiResponse<PushSubscriptionResponse>> register(
			@AuthenticationPrincipal UserDetails principal, @RequestBody PushSubscriptionRequest request) {
		return ResponseEntity.ok(ApiResponse.onSuccess(subscriptions.register(principal.userId(), request)));
	}

	@Override
	@DeleteMapping("/users/me/push-subscriptions/{subscriptionId}")
	public ResponseEntity<Void> delete(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long subscriptionId) {
		subscriptions.delete(principal.userId(), subscriptionId);
		return ResponseEntity.noContent().build();
	}
}
