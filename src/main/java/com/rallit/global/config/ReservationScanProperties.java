package com.rallit.global.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("rallit.reservation-scan")
public record ReservationScanProperties(
    boolean enabled,
    String apiKey,
    @NotNull URI baseUrl,
    @NotBlank String model,
    @NotBlank String effort,
    @Positive long maxTokens,
    @NotNull Duration timeout,
    @PositiveOrZero int maxRetries,
    @Positive int requestsPerMinute,
    @Positive int maxLongEdge,
    @Positive int maxImageTokens,
    @Positive int maxImages,
    @NotNull BigDecimal inputPricePerMillionTokens,
    @NotNull BigDecimal outputPricePerMillionTokens) {
  @Override
  public String toString() {
    return "ReservationScanProperties[redacted]";
  }
}
