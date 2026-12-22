package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;

import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.client.KakaoLocalClient;
import com.rallit.domain.image.service.ImageNormalizer;
import com.rallit.domain.match.client.ReservationExtractor;
import com.rallit.domain.match.client.ReservationExtractor.Outcome;
import com.rallit.domain.match.client.ReservationExtractor.Reservation;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.code.status.ErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.config.S3PresignedProperties;
import com.rallit.global.config.TimeConfig;
import com.rallit.global.storage.PresignedImageStorage;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {"RALLIT_ENV_FILE=.env.test-disabled", "rallit.reservation-scan.enabled=true",
		"rallit.reservation-scan.requests-per-minute=3"})
@AutoConfigureMockMvc
class ReservationScanIntegrationTest extends IntegrationTestSupport {

	private static final String UPLOAD_URL = "https://image-test.s3.example.test/";
	private static final int MAX_BYTES = ImageNormalizer.MAX_BYTES;
	private static final Instant NOW = Instant.parse("2026-12-17T03:00:00Z");
	private static final LocalDate TODAY = LocalDate.ofInstant(NOW, TimeConfig.SERVICE_ZONE);
	private static final KakaoLocalClient.Place JANGCHUNG = new KakaoLocalClient.Place("8152837", "장충테니스장",
			"서울 중구 동호로 241", null, new BigDecimal("37.558651"), new BigDecimal("127.004377"), null,
			"스포츠,레저 > 테니스 > 테니스장");

	@Autowired private MockMvc mvc;
	@Autowired private ObjectMapper json;
	@Autowired private TokenSessionService sessions;
	@Autowired private UserRepository users;
	@Autowired private EntityManager entityManager;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private S3PresignedProperties presignedProperties;
	@MockitoBean private Clock clock;
	@MockitoBean private S3Client client;
	@MockitoBean private PresignedImageStorage presigned;
	@MockitoBean private ReservationExtractor extractor;
	@MockitoBean private KakaoLocalClient kakao;
	@MockitoSpyBean private ImageNormalizer normalizer;
	@MockitoSpyBean private StringRedisTemplate redis;

	private final List<Long> userIds = new ArrayList<>();

	@BeforeEach
	void setUp() throws IOException {
		when(clock.instant()).thenReturn(NOW);
		when(clock.millis()).thenReturn(NOW.toEpochMilli());
		when(extractor.isAvailable()).thenReturn(true);
		when(presigned.signUpload(anyString(), any(MediaType.class), eq((long) MAX_BYTES)))
				.thenAnswer(call -> new PresignedImageStorage.SignedUpload(UPLOAD_URL, Map.of("key", call.getArgument(0)),
						NOW.plus(presignedProperties.uploadLifetime())));
	}

	@AfterEach
	void tearDown() {
		for (Long userId : userIds) {
			jdbc.update("DELETE FROM image_upload WHERE owner_id = ?", userId);
			jdbc.update("DELETE FROM users WHERE id = ?", userId);
		}
	}

	@Test
	void fillsTheReservationAndOffersTheTennisCourtsNamedInTheCapture() throws Exception {
		String member = member();
		var upload = uploaded(member);
		var shop = new KakaoLocalClient.Place("2", "장충테니스샵", "서울 중구", null, new BigDecimal("37.55"),
				new BigDecimal("127.00"), null, "스포츠,레저 > 스포츠용품");
		when(kakao.searchKeyword(any())).thenReturn(new KakaoLocalClient.PlacePage(List.of(shop, JANGCHUNG), 2, true));
		extracted(new Reservation(true, false, false, " 장충테니스장 ", "3", TODAY.plusDays(3).toString(), "14:00", "16:00"));

		scan(member, upload)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("RECOGNIZED"))
				.andExpect(jsonPath("$.result.failureReason").doesNotExist())
				.andExpect(jsonPath("$.result.courtName").value("장충테니스장"))
				.andExpect(jsonPath("$.result.courtNumber").value("3"))
				.andExpect(jsonPath("$.result.date").value(TODAY.plusDays(3).toString()))
				.andExpect(jsonPath("$.result.startTime").value("14:00"))
				.andExpect(jsonPath("$.result.endTime").value("16:00"))
				.andExpect(jsonPath("$.result.courtCandidates.length()").value(1))
				.andExpect(jsonPath("$.result.courtCandidates[0].kakaoPlaceId").value("8152837"));

		var images = ArgumentCaptor.forClass(List.class);
		verify(extractor).extract(images.capture(), eq(TODAY));
		assertThat(images.getValue()).hasSize(1);
		assertThat(lastSearch()).isEqualTo(new KakaoLocalClient.KeywordSearch("장충테니스장", null, null, null, false, 1, 5));
		verify(presigned).deleteUpload(upload.stagingKey());
		verify(client, never()).putObject(any(PutObjectRequest.class), any(RequestBody.class));
		assertThat(jdbc.queryForObject("SELECT completed_at IS NOT NULL FROM image_upload WHERE id = ?", Boolean.class,
				upload.id())).isTrue();
	}

	@Test
	void leavesOutValuesThatCannotOpenAMatch() throws Exception {
		String member = member();
		extracted(new Reservation(true, false, false, null, "3번 코트가 아닌 아주 긴 코트 번호 설명입니다", TODAY.plusDays(15).toString(),
				"16:00", "14:00"));

		scan(member, uploaded(member))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("FAILED"))
				.andExpect(jsonPath("$.result.failureReason").value("UNRECOGNIZED"));

		extracted(new Reservation(true, false, false, null, " A ", TODAY.minusDays(1).toString(), "21:00", "24:00"));
		scan(member, uploaded(member))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("RECOGNIZED"))
				.andExpect(jsonPath("$.result.courtName").doesNotExist())
				.andExpect(jsonPath("$.result.courtNumber").value("A"))
				.andExpect(jsonPath("$.result.date").doesNotExist())
				.andExpect(jsonPath("$.result.startTime").value("21:00"))
				.andExpect(jsonPath("$.result.endTime").value("24:00"))
				.andExpect(jsonPath("$.result.courtCandidates").isEmpty());

		extracted(new Reservation(true, false, false, null, "3", TODAY.plusDays(1).toString(), "10:30", "12:00"));
		String another = member();
		scan(another, uploaded(another))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("RECOGNIZED"))
				.andExpect(jsonPath("$.result.startTime").doesNotExist())
				.andExpect(jsonPath("$.result.endTime").value("12:00"));

		extracted(new Reservation(true, false, false, null, null, "2026-02-30", "25:00", "7:00"));
		scan(member, uploaded(member))
				.andExpect(jsonPath("$.result.status").value("FAILED"));
		verify(kakao, never()).searchKeyword(any());
	}

	@Test
	void explainsWhyNothingWasFilled() throws Exception {
		String member = member();
		Map<String, Reservation> cases = Map.of(
				"NOT_RESERVATION", new Reservation(false, false, false, "장충테니스장", "3", null, null, null),
				"CANCELED", new Reservation(true, true, false, "장충테니스장", "3", TODAY.toString(), "14:00", "16:00"),
				"MULTIPLE_RESERVATIONS", new Reservation(true, false, true, null, null, null, null, null));
		for (var entry : cases.entrySet()) {
			extracted(entry.getValue());
			scan(member, uploaded(member))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.result.status").value("FAILED"))
					.andExpect(jsonPath("$.result.failureReason").value(entry.getKey()))
					.andExpect(jsonPath("$.result.courtName").doesNotExist())
					.andExpect(jsonPath("$.result.courtCandidates").isEmpty());
		}
		String other = member();
		for (var outcome : List.of(Outcome.REFUSED, Outcome.TRUNCATED, Outcome.INVALID_OUTPUT)) {
			when(extractor.extract(anyList(), any())).thenReturn(
					new ReservationExtractor.Result(outcome, null, "claude-haiku-5-5", 100, 10));
			scan(other, uploaded(other))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.result.failureReason").value("UNRECOGNIZED"));
		}
		verify(kakao, never()).searchKeyword(any());
	}

	@Test
	void analyzesEachUploadOnceAndDiscardsTheCaptureEvenWhenClaudeFails() throws Exception {
		String member = member();
		var upload = uploaded(member);
		when(extractor.extract(anyList(), any())).thenThrow(
				new ReservationExtractor.UnavailableException("Claude API returned status 529", null));

		scan(member, upload)
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("RESERVATION_SCAN_UNAVAILABLE"));
		verify(presigned).deleteUpload(upload.stagingKey());

		scan(member, upload)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMAGE_UPLOAD_ALREADY_USED"));
		verify(extractor, times(1)).extract(anyList(), any());
	}

	@Test
	void keepsTheCaptureWhenTheServerIsTooBusyToProcessIt() throws Exception {
		extracted(new Reservation(true, false, false, null, "3", null, null, null));
		String member = member();
		var upload = uploaded(member);
		doThrow(new GeneralException(ErrorStatus._SERVICE_UNAVAILABLE)).doCallRealMethod().when(normalizer)
				.normalizeUpload(any(), anyString(), any());

		scan(member, upload)
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("COMMON503"));
		verify(presigned, never()).deleteUpload(upload.stagingKey());
		assertThat(jdbc.queryForObject("SELECT completed_at IS NULL FROM image_upload WHERE id = ?", Boolean.class,
				upload.id())).isTrue();

		scan(member, upload).andExpect(status().isOk());
		verify(presigned).deleteUpload(upload.stagingKey());
	}

	@Test
	void scansOnlyTheMembersOwnUploadedCapture() throws Exception {
		String owner = member();
		var upload = issue(owner);

		scan(owner, upload)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMAGE_UPLOAD_NOT_READY"));
		stage(upload);
		scan(member(), upload)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_UPLOAD_NOT_FOUND"));
		var profileImage = new Upload(UUID.fromString(json.readTree(initiate("/api/v1/users/me/profile-image/uploads", owner)
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
				.path("result").path("uploadId").asString()));
		stage(profileImage);
		scan(owner, profileImage)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_UPLOAD_NOT_FOUND"));
		mvc.perform(post("/api/v1/host/reservation-scans").header("Authorization", owner)
						.contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
		verify(extractor, never()).extract(anyList(), any());

		extracted(new Reservation(true, false, false, null, "3", null, null, null));
		scan(owner, upload).andExpect(status().isOk());
	}

	@Test
	void limitsScansPerMemberBeforeTheCaptureIsUsed() throws Exception {
		extracted(new Reservation(true, false, false, null, "3", null, null, null));
		String member = member();
		for (int i = 0; i < 3; i++) {
			scan(member, uploaded(member)).andExpect(status().isOk());
		}
		var upload = uploaded(member);
		scan(member, upload)
				.andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.code").value("RESERVATION_SCAN_RATE_LIMITED"));
		verify(presigned, never()).deleteUpload(upload.stagingKey());
		assertThat(jdbc.queryForObject("SELECT completed_at IS NULL FROM image_upload WHERE id = ?", Boolean.class,
				upload.id())).isTrue();

		when(clock.millis()).thenReturn(NOW.plusSeconds(60).toEpochMilli());
		scan(member, upload).andExpect(status().isOk());
	}

	@Test
	void switchesToManualInputWithoutUsingTheCaptureWhenScanLimitsCannotBeChecked() throws Exception {
		String member = member();
		var upload = uploaded(member);
		doThrow(new RedisConnectionFailureException("Simulated Redis outage")).when(redis)
				.execute(any(), anyList(), any(Object[].class));

		scan(member, upload)
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("RESERVATION_SCAN_UNAVAILABLE"));
		verify(presigned, never()).readUpload(upload.stagingKey(), MAX_BYTES);
		verify(extractor, never()).extract(anyList(), any());
	}

	@Test
	void switchesToManualInputWhenScanningIsUnavailable() throws Exception {
		String member = member();
		var upload = uploaded(member);
		when(extractor.isAvailable()).thenReturn(false);

		initiate("/api/v1/host/reservation-scans/uploads", member)
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("RESERVATION_SCAN_UNAVAILABLE"));
		scan(member, upload)
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("RESERVATION_SCAN_UNAVAILABLE"));
		verify(presigned, never()).readUpload(upload.stagingKey(), MAX_BYTES);
	}

	@Test
	void requiresAuthenticationAndOnboarding() throws Exception {
		mvc.perform(post("/api/v1/host/reservation-scans/uploads").contentType(MediaType.APPLICATION_JSON)
				.content("{}")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/v1/host/reservation-scans").contentType(MediaType.APPLICATION_JSON)
				.content("{}")).andExpect(status().isUnauthorized());

		String suffix = UUID.randomUUID().toString().substring(0, 8);
		var onboarding = users.saveAndFlush(User.signUp("대기" + suffix, "scan-" + suffix + "@example.test"));
		userIds.add(onboarding.getId());
		String bearer = bearer(onboarding.getId());
		initiate("/api/v1/host/reservation-scans/uploads", bearer)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("MATCH_ONBOARDING_REQUIRED"));
		scan(bearer, new Upload(UUID.randomUUID()))
				.andExpect(status().isForbidden());
	}

	private void extracted(Reservation reservation) {
		when(extractor.extract(anyList(), any())).thenReturn(
				new ReservationExtractor.Result(Outcome.COMPLETED, reservation, "claude-haiku-5-5", 3200, 90));
	}

	private KakaoLocalClient.KeywordSearch lastSearch() {
		var captor = ArgumentCaptor.forClass(KakaoLocalClient.KeywordSearch.class);
		verify(kakao).searchKeyword(captor.capture());
		return captor.getValue();
	}

	private Upload uploaded(String member) throws Exception {
		var upload = issue(member);
		stage(upload);
		return upload;
	}

	private Upload issue(String member) throws Exception {
		var response = initiate("/api/v1/host/reservation-scans/uploads", member)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.result.url").value(UPLOAD_URL))
				.andReturn().getResponse().getContentAsString();
		return new Upload(UUID.fromString(json.readTree(response).path("result").path("uploadId").asString()));
	}

	private void stage(Upload upload) throws IOException {
		when(presigned.readUpload(upload.stagingKey(), MAX_BYTES)).thenReturn(Optional.of(
				new PresignedImageStorage.StagedImage(PNG, "image/png")));
	}

	private ResultActions initiate(String path, String member) throws Exception {
		return mvc.perform(post(path).header("Authorization", member).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("fileName", "reservation.png", "contentType", "image/png",
						"size", PNG.length))));
	}

	private ResultActions scan(String member, Upload upload) throws Exception {
		return mvc.perform(post("/api/v1/host/reservation-scans").header("Authorization", member)
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("uploadId", upload.id().toString()))));
	}

	private String member() {
		var user = users.save(EntityFixtures.user(entityManager, "스캔" + UUID.randomUUID().toString().substring(0, 8),
				Gender.FEMALE));
		userIds.add(user.getId());
		return bearer(user.getId());
	}

	private String bearer(long userId) {
		return "Bearer " + sessions.login(userId, LoginTarget.SERVICE).accessToken();
	}

	private static final byte[] PNG = png();

	private static byte[] png() {
		try {
			var out = new ByteArrayOutputStream();
			ImageIO.write(new BufferedImage(40, 80, BufferedImage.TYPE_INT_RGB), "png", out);
			return out.toByteArray();
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	private record Upload(UUID id) {
		String stagingKey() {
			return "image-uploads/" + id;
		}
	}
}
