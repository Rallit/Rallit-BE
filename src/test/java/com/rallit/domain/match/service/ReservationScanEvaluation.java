package com.rallit.domain.match.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

import com.rallit.domain.image.enums.ImageUploadPurpose;
import com.rallit.domain.image.service.ImageNormalizer;
import com.rallit.domain.match.client.ClaudeReservationExtractor;
import com.rallit.domain.match.client.ReservationExtractor;
import com.rallit.global.config.ReservationScanProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@EnabledIfEnvironmentVariable(named = "SCAN_EVAL_DIR", matches = ".+")
class ReservationScanEvaluation {

	private static final Map<String, Function<ReservationExtractor.Reservation, String>> FIELDS = fields();
	private static final Map<String, Predicate<ReservationExtractor.Reservation>> FLAGS = flags();

	@Test
	void reportsAccuracyLatencyAndCost() throws IOException {
		var directory = Path.of(System.getenv("SCAN_EVAL_DIR"));
		var json = JsonMapper.builder().build();
		List<Sample> samples = json.readValue(directory.resolve("labels.json").toFile(), new TypeReference<>() {
		});
		var properties = new ReservationScanProperties(true, apiKey(),
				URI.create("https://api.anthropic.com"), env("RESERVATION_SCAN_MODEL", "claude-haiku-5-5"),
				env("RESERVATION_SCAN_EFFORT", "low"), 4096, Duration.ofSeconds(60), 1, 5, 2576, 4784, 4,
				new BigDecimal(env("RESERVATION_SCAN_INPUT_PRICE", "0.10")),
				new BigDecimal(env("RESERVATION_SCAN_OUTPUT_PRICE", "0.50")));
		var normalizer = new ImageNormalizer();
		var images = new ReservationScanImages(properties);
		var extractor = new ClaudeReservationExtractor(properties, json);
		var correct = new LinkedHashMap<String, Integer>();
		var wrong = new LinkedHashMap<String, Integer>();
		var missed = new LinkedHashMap<String, Integer>();
		var flagCorrect = new LinkedHashMap<String, Integer>();
		var latencies = new ArrayList<Long>();
		var details = new StringBuilder();
		int allCorrect = 0;
		long inputTokens = 0;
		long outputTokens = 0;
		try {
			for (Sample sample : samples) {
				var normalized = normalizer.normalizeUpload(Files.readAllBytes(directory.resolve(sample.file())),
						sample.file(), ImageUploadPurpose.RESERVATION_SCAN);
				var slices = images.slice(normalized);
				long started = System.nanoTime();
				var result = extractor.extract(slices, sample.today() == null ? LocalDate.now() : sample.today());
				latencies.add(Duration.ofNanos(System.nanoTime() - started).toMillis());
				inputTokens += result.inputTokens();
				outputTokens += result.outputTokens();
				boolean all = true;
				details.append(sample.file()).append(" outcome=").append(result.outcome()).append(" images=")
						.append(slices.size());
				for (var field : FIELDS.entrySet()) {
					String expected = normalize(field.getValue().apply(sample.expected()));
					String actual = result.reservation() == null ? null
							: normalize(field.getValue().apply(result.reservation()));
					if (Objects.equals(expected, actual)) {
						correct.merge(field.getKey(), 1, Integer::sum);
						continue;
					}
					all = false;
					(actual == null ? missed : wrong).merge(field.getKey(), 1, Integer::sum);
					details.append(" ").append(field.getKey()).append("[expected=").append(expected).append(", actual=")
							.append(actual).append("]");
				}
				for (var flag : FLAGS.entrySet()) {
					boolean expected = flag.getValue().test(sample.expected());
					Boolean actual = result.reservation() == null ? null : flag.getValue().test(result.reservation());
					if (Objects.equals(expected, actual)) {
						flagCorrect.merge(flag.getKey(), 1, Integer::sum);
						continue;
					}
					details.append(" ").append(flag.getKey()).append("[expected=").append(expected).append(", actual=")
							.append(actual).append("]");
				}
				if (all) allCorrect++;
				details.append(System.lineSeparator());
			}
		} finally {
			extractor.destroy();
		}

		int total = samples.size();
		var report = new StringBuilder("model=%s effort=%s samples=%d%n".formatted(properties.model(),
				properties.effort(), total));
		for (String field : FIELDS.keySet()) {
			report.append("%-12s correct %s  wrong %s  null %s%n".formatted(field, rate(correct.get(field), total),
					rate(wrong.get(field), total), rate(missed.get(field), total)));
		}
		for (String flag : FLAGS.keySet()) {
			report.append("%-20s correct %s%n".formatted(flag, rate(flagCorrect.get(flag), total)));
		}
		latencies.sort(null);
		BigDecimal cost = properties.inputPricePerMillionTokens().multiply(BigDecimal.valueOf(inputTokens))
				.add(properties.outputPricePerMillionTokens().multiply(BigDecimal.valueOf(outputTokens)))
				.divide(BigDecimal.valueOf(1_000_000), 6, RoundingMode.HALF_UP);
		report.append("all 5 correct %s%n".formatted(rate(allCorrect, total)))
				.append("latency avg %dms p95 %dms%n".formatted(
						Math.round(latencies.stream().mapToLong(Long::longValue).average().orElse(0)),
						latencies.isEmpty() ? 0 : latencies.get((int) Math.ceil(latencies.size() * 0.95) - 1)))
				.append("tokens input %d output %d, estimated cost total $%s per scan $%s%n".formatted(inputTokens,
						outputTokens, cost, total == 0 ? 0 : cost.divide(BigDecimal.valueOf(total), 6, RoundingMode.HALF_UP)))
				.append(System.lineSeparator()).append(details);
		Files.writeString(directory.resolve("scan-eval-report.txt"), report);
		System.out.print(report);
	}

	private static Map<String, Function<ReservationExtractor.Reservation, String>> fields() {
		var fields = new LinkedHashMap<String, Function<ReservationExtractor.Reservation, String>>();
		fields.put("courtName", ReservationExtractor.Reservation::courtName);
		fields.put("courtNumber", ReservationExtractor.Reservation::courtNumber);
		fields.put("useDate", ReservationExtractor.Reservation::useDate);
		fields.put("startTime", ReservationExtractor.Reservation::startTime);
		fields.put("endTime", ReservationExtractor.Reservation::endTime);
		return fields;
	}

	private static Map<String, Predicate<ReservationExtractor.Reservation>> flags() {
		var flags = new LinkedHashMap<String, Predicate<ReservationExtractor.Reservation>>();
		flags.put("reservationDocument", ReservationExtractor.Reservation::reservationDocument);
		flags.put("canceled", ReservationExtractor.Reservation::canceled);
		flags.put("multipleReservations", ReservationExtractor.Reservation::multipleReservations);
		return flags;
	}

	private static String normalize(String value) {
		return value == null || value.isBlank() ? null : value.replaceAll("\\s+", "");
	}

	private static String rate(Integer count, int total) {
		int value = count == null ? 0 : count;
		return "%d/%d (%d%%)".formatted(value, total, total == 0 ? 0 : value * 100 / total);
	}

	private static String apiKey() throws IOException {
		String key = System.getenv("ANTHROPIC_API_KEY");
		if (key != null && !key.isBlank()) return key;
		var file = Path.of(".env");
		if (Files.exists(file)) {
			for (String line : Files.readAllLines(file)) {
				if (line.startsWith("ANTHROPIC_API_KEY=") && line.length() > "ANTHROPIC_API_KEY=".length()) {
					return line.substring("ANTHROPIC_API_KEY=".length()).strip();
				}
			}
		}
		throw new IllegalStateException("Set ANTHROPIC_API_KEY in the environment or in .env");
	}

	private static String env(String name, String defaultValue) {
		String value = System.getenv(name);
		return value == null || value.isBlank() ? defaultValue : value;
	}

	record Sample(String file, LocalDate today, ReservationExtractor.Reservation expected) {
	}
}
