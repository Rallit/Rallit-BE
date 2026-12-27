package com.rallit.domain.notification.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.Signature;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.notification.FakePushService;
import com.rallit.domain.notification.client.WebPushClient.Result;
import com.rallit.domain.notification.entity.PushSubscription;
import com.rallit.global.config.WebPushConfiguration;
import com.rallit.global.config.WebPushProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class WebPushClientTest {

	private static final byte[] PAYLOAD = "{\"title\":\"테니스초보님이 매치를 신청했어요\"}".getBytes(StandardCharsets.UTF_8);

	private static final Instant NOW = Instant.parse("2026-12-22T09:00:00Z");

	private final FakePushService push = new FakePushService();
	private final FakePushService.VapidKeyPair keys = FakePushService.vapidKeys();
	private final WebPushClient client = client(keys.publicKey(), keys.privateKey());

	@AfterEach
	void tearDown() {
		push.close();
	}

	@Test
	void sendsAMessageOnlyTheBrowserCanRead() throws Exception {
		assertThat(send("/device")).isEqualTo(Result.SENT);

		var request = push.take();
		assertThat(request.payload()).isEqualTo(new String(PAYLOAD, StandardCharsets.UTF_8));
		assertThat(new String(request.body(), StandardCharsets.UTF_8)).doesNotContain("테니스초보");
		assertThat(request.header("Content-encoding")).isEqualTo("aes128gcm");
		assertThat(request.header("Ttl")).isEqualTo("86400");
		assertThat(request.header("Urgency")).isEqualTo("high");
	}

	@Test
	void signsTheRequestWithTheServerKey() throws Exception {
		send("/device");

		String authorization = push.take().header("Authorization");
		assertThat(authorization).startsWith("vapid t=").endsWith(", k=" + keys.publicKey());
		String[] token = authorization.substring("vapid t=".length(), authorization.indexOf(',')).split("\\.");
		String claims = new String(Base64.getUrlDecoder().decode(token[1]), StandardCharsets.UTF_8);
		assertThat(JsonPath.<String>read(claims, "$.aud")).isEqualTo(push.origin());
		assertThat(JsonPath.<String>read(claims, "$.sub")).isEqualTo("https://rallit.co.kr");
		assertThat(Instant.ofEpochSecond(JsonPath.<Number>read(claims, "$.exp").longValue()))
				.isBetween(Instant.now(), Instant.now().plus(Duration.ofHours(24)));
		var signature = Signature.getInstance("SHA256withECDSAinP1363Format");
		signature.initVerify(FakePushService.publicKey(Base64.getUrlDecoder().decode(keys.publicKey())));
		signature.update((token[0] + "." + token[1]).getBytes(StandardCharsets.US_ASCII));
		assertThat(signature.verify(Base64.getUrlDecoder().decode(token[2]))).isTrue();
	}

	@ParameterizedTest
	@ValueSource(ints = {404, 410})
	void reportsASubscriptionTheBrowserDropped(int status) {
		push.reply("/device", status);

		assertThat(send("/device")).isEqualTo(Result.EXPIRED);
	}

	@ParameterizedTest
	@ValueSource(ints = {429, 503})
	void triesAgainWhenThePushServiceIsBusy(int status) throws Exception {
		push.reply("/device", status, 201);

		assertThat(send("/device")).isEqualTo(Result.SENT);

		assertThat(push.take()).isNotNull();
		assertThat(push.take()).isNotNull();
	}

	@ParameterizedTest
	@ValueSource(ints = {302, 400, 403, 413})
	void givesUpWithoutRetryingWhenTheRequestIsRefused(int status, CapturedOutput output) throws Exception {
		push.reply("/device-secret", status);

		assertThat(send("/device-secret")).isEqualTo(Result.FAILED);

		assertThat(push.take().path()).isEqualTo("/device-secret");
		assertThat(push.takeWithin(1500)).isNull();
		assertThat(output).contains("Web push failed: host=127.0.0.1").doesNotContain("device-secret");
	}

	@Test
	void reportsAFailureWhenThePushServiceIsUnreachable(CapturedOutput output) {
		var subscription = push.subscription(null, "/device-secret");
		push.close();

		assertThat(client.send(subscription, PAYLOAD, null, () -> true)).isEqualTo(Result.FAILED);

		assertThat(output).contains("Web push failed: host=127.0.0.1").doesNotContain("device-secret");
	}

	@Test
	void doesNotKeepTryingAnAddressThatDoesNotExist() {
		var subscription = new PushSubscription(null, "https://rallit.invalid/device-secret", push.p256dh(), push.auth());
		var startedAt = Instant.now();

		assertThat(client.send(subscription, PAYLOAD, null, () -> true)).isEqualTo(Result.FAILED);

		assertThat(Duration.between(startedAt, Instant.now())).isLessThan(Duration.ofSeconds(3));
	}

	@Test
	void sendsNothingWhenTheBrowserIsNoLongerTheRecipients() throws Exception {
		assertThat(client.send(push.subscription(null, "/device"), PAYLOAD, null, () -> false)).isEqualTo(Result.SKIPPED);

		assertThat(push.takeWithin(200)).isNull();
	}

	@ParameterizedTest
	@CsvSource({"PT6H, 21600", "PT0.5S, 0", "PT24H, 86400", "PT25H, 86400"})
	void keepsTheMessageOnlyWhileItIsTrue(Duration remaining, String timeToLive) throws Exception {
		assertThat(client.send(push.subscription(null, "/device"), PAYLOAD, NOW.plus(remaining), () -> true))
				.isEqualTo(Result.SENT);

		assertThat(push.take().header("Ttl")).isEqualTo(timeToLive);
	}

	@Test
	void deliversOnlyToOnlineBrowsersWhenMessagesAreNotKept() throws Exception {
		var keepsNothing = client(keys.publicKey(), keys.privateKey(), Clock.fixed(NOW, ZoneOffset.UTC), Duration.ZERO);

		assertThat(keepsNothing.send(push.subscription(null, "/device"), PAYLOAD, null, () -> true)).isEqualTo(Result.SENT);

		assertThat(push.take().header("Ttl")).isEqualTo("0");
	}

	@Test
	void sendsNothingAfterTheMessageStopsBeingTrue() throws Exception {
		assertThat(client.send(push.subscription(null, "/device"), PAYLOAD, NOW, () -> true)).isEqualTo(Result.SKIPPED);

		assertThat(push.takeWithin(200)).isNull();
	}

	@Test
	void sendsNothingWhenTheMessageStopsBeingTrueWhileCheckingTheRecipient() throws Exception {
		Clock clock = mock();
		when(clock.instant()).thenReturn(NOW);

		assertThat(client(keys.publicKey(), keys.privateKey(), clock).send(push.subscription(null, "/device"), PAYLOAD,
				NOW.plusSeconds(1), () -> {
					when(clock.instant()).thenReturn(NOW.plusSeconds(1));
					return true;
				})).isEqualTo(Result.SKIPPED);

		assertThat(push.takeWithin(200)).isNull();
	}

	@Test
	void isOffWithoutKeys() {
		assertThat(client("", "").isEnabled()).isFalse();
		assertThat(client.isEnabled()).isTrue();
	}

	private Result send(String path) {
		return client.send(push.subscription(null, path), PAYLOAD, null, () -> true);
	}

	private static WebPushClient client(String publicKey, String privateKey) {
		return client(publicKey, privateKey, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	private static WebPushClient client(String publicKey, String privateKey, Clock clock) {
		return client(publicKey, privateKey, clock, Duration.ofDays(1));
	}

	private static WebPushClient client(String publicKey, String privateKey, Clock clock, Duration timeToLive) {
		var properties = new WebPushProperties(publicKey, privateKey, "https://rallit.co.kr", timeToLive,
				Duration.ofSeconds(1), Duration.ofSeconds(1));
		return new WebPushClient(new WebPushConfiguration().webPushRestClient(properties), properties, clock);
	}
}
