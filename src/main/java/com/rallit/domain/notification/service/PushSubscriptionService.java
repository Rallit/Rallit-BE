package com.rallit.domain.notification.service;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

import com.rallit.domain.notification.dto.PushPublicKeyResponse;
import com.rallit.domain.notification.dto.PushSubscriptionRequest;
import com.rallit.domain.notification.dto.PushSubscriptionResponse;
import com.rallit.domain.notification.entity.PushSubscription;
import com.rallit.domain.notification.exception.NotificationErrorStatus;
import com.rallit.domain.notification.repository.PushSubscriptionRepository;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.code.status.ErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.config.WebPushProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PushSubscriptionService {

	private final PushSubscriptionRepository subscriptions;
	private final UserRepository users;
	private final WebPushProperties properties;
	private final Clock clock;

	public PushPublicKeyResponse getPublicKey() {
		requireEnabled();
		return new PushPublicKeyResponse(properties.publicKey());
	}

	@Transactional
	public PushSubscriptionResponse register(Long userId, PushSubscriptionRequest request) {
		requireEnabled();
		var user = users.findByIdForUpdate(userId).orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
		subscriptions.register(new PushSubscription(user, request.endpoint(),
				request.keys().p256dh(), request.keys().auth()), clock.instant().truncatedTo(ChronoUnit.MICROS));
		subscriptions.deleteAllButRecent(userId, PushSubscription.MAX_PER_USER);
		return new PushSubscriptionResponse(subscriptions.findIdByEndpoint(request.endpoint()));
	}

	public void delete(Long userId, Long subscriptionId) {
		subscriptions.deleteByIdAndUserId(subscriptionId, userId);
	}

	private void requireEnabled() {
		if (!properties.enabled()) {
			throw new GeneralException(NotificationErrorStatus.WEB_PUSH_UNAVAILABLE);
		}
	}
}
