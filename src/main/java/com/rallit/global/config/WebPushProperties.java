package com.rallit.global.config;

import java.time.Duration;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("rallit.web-push")
public record WebPushProperties(
		String publicKey,
		String privateKey,
		@NotBlank String subject,
		@NotNull Duration timeToLive,
		@NotNull Duration connectTimeout,
		@NotNull Duration readTimeout) {

	public boolean enabled() {
		return StringUtils.hasText(publicKey) && StringUtils.hasText(privateKey);
	}

	@AssertTrue(message = "WEB_PUSH_PUBLIC_KEY and WEB_PUSH_PRIVATE_KEY must be set together")
	public boolean isKeyPairComplete() {
		return StringUtils.hasText(publicKey) == StringUtils.hasText(privateKey);
	}

	@Override
	public String toString() {
		return "WebPushProperties[redacted]";
	}
}
