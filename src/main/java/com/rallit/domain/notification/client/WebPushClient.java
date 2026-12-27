package com.rallit.domain.notification.client;

import java.net.URI;
import java.nio.channels.UnresolvedAddressException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.function.BooleanSupplier;

import com.interaso.webpush.VapidKeys;
import com.interaso.webpush.WebPush;
import com.rallit.domain.notification.entity.PushSubscription;
import com.rallit.global.config.WebPushProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Slf4j
@Component
public class WebPushClient {

	private final RestClient client;
	private final WebPushProperties properties;
	private final Clock clock;
	private final WebPush webPush;
	private final RetryTemplate retry = new RetryTemplate(RetryPolicy.builder()
			.maxRetries(2)
			.delay(Duration.ofSeconds(1))
			.multiplier(3)
			.timeout(Duration.ofSeconds(10))
			.includes(ResourceAccessException.class, HttpServerErrorException.class,
					HttpClientErrorException.TooManyRequests.class)
			.predicate(failure -> !(NestedExceptionUtils.getRootCause(failure) instanceof UnresolvedAddressException))
			.build());

	public WebPushClient(@Qualifier("webPushRestClient") RestClient client, WebPushProperties properties,
			Clock clock) {
		this.client = client;
		this.properties = properties;
		this.clock = clock;
		this.webPush = properties.enabled() ? new WebPush(properties.subject(),
				VapidKeys.fromUncompressedBytes(properties.publicKey(), properties.privateKey())) : null;
	}

	public boolean isEnabled() {
		return properties.enabled();
	}

	public Result send(PushSubscription subscription, byte[] payload, Instant pushUntil, BooleanSupplier stillOwned) {
		var endpoint = URI.create(subscription.getEndpoint());
		try {
			var status = retry.execute(() -> {
				if (!stillOwned.getAsBoolean()) {
					return null;
				}
				var now = clock.instant();
				if (pushUntil != null && !now.isBefore(pushUntil)) {
					return null;
				}
				return post(endpoint, subscription, payload, timeToLive(now, pushUntil));
			});
			if (status == null) {
				return Result.SKIPPED;
			}
			return status.is2xxSuccessful() ? Result.SENT : failed(endpoint, status, "UnexpectedStatus");
		} catch (RetryException exhausted) {
			var failure = exhausted.getLastException();
			var status = failure instanceof RestClientResponseException response ? response.getStatusCode() : null;
			if (status == HttpStatus.NOT_FOUND || status == HttpStatus.GONE) {
				return Result.EXPIRED;
			}
			return failed(endpoint, status, failure.getClass().getSimpleName());
		}
	}

	private Duration timeToLive(Instant now, Instant pushUntil) {
		var limit = properties.timeToLive();
		if (pushUntil == null) {
			return limit;
		}
		var remaining = Duration.between(now, pushUntil);
		return remaining.compareTo(limit) < 0 ? remaining : limit;
	}

	private HttpStatusCode post(URI endpoint, PushSubscription subscription, byte[] payload, Duration timeToLive) {
		var headers = webPush.getHeaders(endpoint.toString(), (int) timeToLive.toSeconds(), null, WebPush.Urgency.High);
		var body = webPush.getBody(payload, decode(subscription.getP256dh()), decode(subscription.getAuth()));
		return client.post().uri(endpoint)
				.headers(target -> headers.forEach(target::set))
				.body(body)
				.retrieve()
				.toBodilessEntity()
				.getStatusCode();
	}

	private static Result failed(URI endpoint, HttpStatusCode status, String reason) {
		log.warn("Web push failed: host={}, status={}, reason={}", endpoint.getHost(),
				status == null ? null : status.value(), reason);
		return Result.FAILED;
	}

	private static byte[] decode(String key) {
		return Base64.getUrlDecoder().decode(key);
	}

	public enum Result {
		SENT,
		EXPIRED,
		SKIPPED,
		FAILED
	}
}
