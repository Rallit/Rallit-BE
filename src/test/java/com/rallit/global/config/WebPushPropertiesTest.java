package com.rallit.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import jakarta.validation.Validation;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WebPushPropertiesTest {

	@ParameterizedTest
	@CsvSource({"public, private, true", "'', '', true", "public, '', false", "'', private, false"})
	void needsBothKeysOrNeither(String publicKey, String privateKey, boolean valid) {
		var properties = new WebPushProperties(publicKey, privateKey, "https://rallit.co.kr", Duration.ofDays(1),
				Duration.ofSeconds(1), Duration.ofSeconds(1));

		try (var factory = Validation.buildDefaultValidatorFactory()) {
			assertThat(factory.getValidator().validate(properties).isEmpty()).isEqualTo(valid);
		}
	}
}
