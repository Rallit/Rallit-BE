package com.rallit.domain.match.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.rallit.global.config.ReservationScanProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class ClaudeReservationExtractorTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);
	private static final byte[] IMAGE = {1, 2, 3, 4};

	private final ObjectMapper json = JsonMapper.builder().build();
	private final AtomicReference<String> requestBody = new AtomicReference<>();
	private final AtomicReference<String> authorization = new AtomicReference<>();
	private final AtomicReference<String> responseBody = new AtomicReference<>();
	private final AtomicReference<Integer> responseStatus = new AtomicReference<>(200);
	private HttpServer server;
	private ClaudeReservationExtractor extractor;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/messages", exchange -> {
			requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
			byte[] body = responseBody.get().getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			exchange.sendResponseHeaders(responseStatus.get(), body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		server.start();
		extractor = new ClaudeReservationExtractor(properties("sk-ant-api03-test"), json);
	}

	@AfterEach
	void stopServer() {
		extractor.destroy();
		server.stop(0);
	}

	@Test
	void sendsTheImagesWithAStrictSchemaAndLowEffortAndReadsTheReservation() {
		respond("end_turn", """
				{"reservationDocument":true,"canceled":false,"multipleReservations":false,"courtName":"장충테니스장",\
				"courtNumber":"3","useDate":"2026-12-24","startTime":"14:00","endTime":"16:00"}""");

		var result = extractor.extract(List.of(new ReservationExtractor.Image(IMAGE, "image/png"),
				new ReservationExtractor.Image(IMAGE, "image/png")), TODAY);

		assertThat(result.outcome()).isEqualTo(ReservationExtractor.Outcome.COMPLETED);
		assertThat(result.reservation()).isEqualTo(new ReservationExtractor.Reservation(true, false, false, "장충테니스장",
				"3", "2026-12-24", "14:00", "16:00"));
		assertThat(result.model()).isEqualTo("claude-haiku-5-5");
		assertThat(result.inputTokens()).isEqualTo(3200);
		assertThat(result.outputTokens()).isEqualTo(90);

		assertThat(authorization.get()).isEqualTo("Bearer sk-ant-api03-test");
		JsonNode request = json.readTree(requestBody.get());
		assertThat(request.path("model").asString()).isEqualTo("claude-haiku-5-5");
		assertThat(request.path("max_tokens").asLong()).isEqualTo(4096);
		assertThat(request.path("inference_geo").asString()).isEqualTo("us");
		assertThat(request.path("system").asString()).contains("결제일", "신청일", "취소 마감일", "return null");
		assertThat(request.path("output_config").path("effort").asString()).isEqualTo("low");
		var schema = request.path("output_config").path("format").path("schema");
		assertThat(request.path("output_config").path("format").path("type").asString()).isEqualTo("json_schema");
		assertThat(schema.path("additionalProperties").asBoolean(true)).isFalse();
		assertThat(schema.path("required")).hasSize(8);
		assertThat(schema.path("properties").path("useDate").path("type").toString()).isEqualTo("[\"string\",\"null\"]");
		var content = request.path("messages").get(0).path("content");
		assertThat(content).hasSize(3);
		assertThat(content.get(0).path("type").asString()).isEqualTo("image");
		assertThat(content.get(0).path("source").path("media_type").asString()).isEqualTo("image/png");
		assertThat(content.get(0).path("source").path("data").asString())
				.isEqualTo(Base64.getEncoder().encodeToString(IMAGE));
		assertThat(content.get(2).path("text").asString()).contains("2026-12-17", "2 images");
		assertThat(request.has("thinking")).isFalse();
		assertThat(request.has("temperature")).isFalse();
	}

	@Test
	void reportsRefusalsTruncationAndInvalidOutputWithoutAReservation() {
		respond("refusal", "");
		assertThat(extractOne().outcome()).isEqualTo(ReservationExtractor.Outcome.REFUSED);

		respond("max_tokens", "{\"reservationDocument\":tr");
		assertThat(extractOne().outcome()).isEqualTo(ReservationExtractor.Outcome.TRUNCATED);

		respond("end_turn", "not json");
		var invalid = extractOne();
		assertThat(invalid.outcome()).isEqualTo(ReservationExtractor.Outcome.INVALID_OUTPUT);
		assertThat(invalid.reservation()).isNull();
		assertThat(invalid.inputTokens()).isEqualTo(3200);
	}

	@Test
	void turnsApiFailuresIntoUnavailable() {
		responseStatus.set(529);
		responseBody.set("{\"type\":\"error\",\"error\":{\"type\":\"overloaded_error\",\"message\":\"Overloaded\"}}");

		assertThatThrownBy(this::extractOne).isInstanceOf(ReservationExtractor.UnavailableException.class)
				.hasMessage("Claude API returned status 529");
	}

	@Test
	void isUnavailableWithoutAnApiKey() {
		var unconfigured = new ClaudeReservationExtractor(properties(""), json);

		assertThat(unconfigured.isAvailable()).isFalse();
		assertThat(extractor.isAvailable()).isTrue();
		assertThatThrownBy(() -> unconfigured.extract(List.of(), TODAY))
				.isInstanceOf(ReservationExtractor.UnavailableException.class);
	}

	private ReservationExtractor.Result extractOne() {
		return extractor.extract(List.of(new ReservationExtractor.Image(IMAGE, "image/jpeg")), TODAY);
	}

	private void respond(String stopReason, String text) {
		var message = json.createObjectNode()
				.put("id", "msg_test")
				.put("type", "message")
				.put("role", "assistant")
				.put("model", "claude-haiku-5-5")
				.put("stop_reason", stopReason)
				.putNull("stop_sequence");
		message.putArray("content").addObject().put("type", "text").put("text", text);
		message.putObject("usage").put("input_tokens", 3200).put("output_tokens", 90);
		responseBody.set(message.toString());
	}

	private ReservationScanProperties properties(String key) {
		return new ReservationScanProperties(true, key,
				URI.create("http://127.0.0.1:" + (server == null ? 1 : server.getAddress().getPort())), "claude-haiku-5-5",
				"low", 4096, Duration.ofSeconds(5), 0, 5, 2576, 4784, 4, new BigDecimal("0.11"), new BigDecimal("0.55"));
	}
}
