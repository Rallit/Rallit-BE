package com.rallit.domain.notification.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Duration;

import com.rallit.domain.notification.dto.PushSubscriptionRequest;
import com.rallit.domain.notification.exception.NotificationErrorStatus;
import com.rallit.domain.notification.repository.PushSubscriptionRepository;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.config.WebPushProperties;
import org.junit.jupiter.api.Test;

class PushSubscriptionServiceTest {

	private final PushSubscriptionRepository subscriptions = mock();
	private final PushSubscriptionService service = new PushSubscriptionService(subscriptions, mock(UserRepository.class),
			new WebPushProperties("", "", "https://rallit.co.kr", Duration.ofDays(1), Duration.ofSeconds(1),
					Duration.ofSeconds(1)), Clock.systemUTC());

	@Test
	void isUnavailableWithoutServerKeys() {
		var request = new PushSubscriptionRequest("https://web.push.apple.com/a", new PushSubscriptionRequest.Keys("", ""));

		assertThatThrownBy(service::getPublicKey)
				.hasFieldOrPropertyWithValue("code", NotificationErrorStatus.WEB_PUSH_UNAVAILABLE);
		assertThatThrownBy(() -> service.register(1L, request))
				.hasFieldOrPropertyWithValue("code", NotificationErrorStatus.WEB_PUSH_UNAVAILABLE);
		verifyNoInteractions(subscriptions);
	}
}
