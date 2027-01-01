package com.rallit.global.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("rallit.encryption")
public record EncryptionProperties(@NotBlank String key) {

	@Override
	public String toString() {
		return "EncryptionProperties[redacted]";
	}
}
