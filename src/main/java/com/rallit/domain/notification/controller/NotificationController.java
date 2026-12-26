package com.rallit.domain.notification.controller;

import com.rallit.domain.notification.controller.swagger.NotificationSwagger;
import com.rallit.domain.notification.dto.NotificationResponse;
import com.rallit.domain.notification.enums.NotificationCategory;
import com.rallit.domain.notification.service.NotificationService;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.security.authentication.UserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/v1", produces = MediaType.APPLICATION_JSON_VALUE)
public class NotificationController implements NotificationSwagger {

	private final NotificationService notifications;

	@Override
	@GetMapping("/users/me/notifications")
	public ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> list(
			@AuthenticationPrincipal UserDetails principal,
			@RequestParam(required = false) NotificationCategory category,
			@RequestParam(defaultValue = "false") boolean unreadOnly,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return ResponseEntity.ok(ApiResponse.onSuccess(
				notifications.list(principal.userId(), category, unreadOnly, page, size)));
	}

	@Override
	@PutMapping("/notifications/{notificationId}/read")
	public ResponseEntity<ApiResponse<Void>> read(
			@AuthenticationPrincipal UserDetails principal, @PathVariable Long notificationId) {
		notifications.read(principal.userId(), notificationId);
		return ResponseEntity.ok(ApiResponse.onSuccess(null));
	}
}
