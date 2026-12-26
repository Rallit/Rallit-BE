package com.rallit.domain.notification.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import jakarta.validation.Validation;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PushSubscriptionRequestTest {

	private static final String HOST = "https://fcm.googleapis.com/";
	private static final long SMALL_STACK_BYTES = 256 * 1024;

	@ParameterizedTest
	@CsvSource({"2048, true", "2049, false", "100000, false"})
	void checksLongAddressesWithoutRunningOutOfStack(int length, boolean valid) throws Exception {
		var endpoint = HOST + "a".repeat(length - HOST.length());
		var result = new CompletableFuture<Boolean>();
		try (var factory = Validation.buildDefaultValidatorFactory()) {
			var validator = factory.getValidator();
			new Thread(null, () -> {
				try {
					result.complete(validator.validateValue(PushSubscriptionRequest.class, "endpoint", endpoint).isEmpty());
				} catch (Throwable failure) {
					result.completeExceptionally(failure);
				}
			}, "small-stack", SMALL_STACK_BYTES).start();

			assertThat(result.get(10, TimeUnit.SECONDS)).isEqualTo(valid);
		}
	}
}
