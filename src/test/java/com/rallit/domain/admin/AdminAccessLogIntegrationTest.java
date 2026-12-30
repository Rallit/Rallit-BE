package com.rallit.domain.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.court.repository.CourtSlotRepository;
import com.rallit.domain.match.dto.request.MatchApplicationPaymentInfoRequest;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.service.MatchApplicationService;
import com.rallit.domain.match.service.MatchPaymentService;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled", webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class AdminAccessLogIntegrationTest extends IntegrationTestSupport {

	private static final String ADMIN_ORIGIN = "https://admin.rallit.co.kr";

	private static final String ADMIN_IP = "203.0.113.7";

	private static final String LONGEST_IP = "2001:0db8:0000:0000:0000:ffff:192.168.100.200";

	private static final String TOO_LONG_IP = LONGEST_IP + "0";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private TokenSessionService sessions;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private CourtRepository courtRepository;

	@Autowired
	private CourtSlotRepository courtSlotRepository;

	@Autowired
	private MatchRepository matchRepository;

	@Autowired
	private MatchApplicationService matchApplicationService;

	@Autowired
	private MatchPaymentService matchPaymentService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TransactionTemplate transaction;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private Clock clock;

	@LocalServerPort
	private int port;

	private final List<Long> userIds = new ArrayList<>();

	private User host;

	private User admin;

	private Match match;

	@BeforeEach
	void setUp() {
		host = activeUser(Gender.MALE);
		admin = activeUser(Gender.MALE);
		jdbcTemplate.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin.getId());
		Instant startsAt = clock.instant().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
		Court court = courtRepository.save(EntityFixtures.court());
		CourtSlot courtSlot = courtSlotRepository.save(EntityFixtures.courtSlot(court, host, "1", startsAt));
		match = matchRepository.save(EntityFixtures.match(courtSlot, host));
		jdbcTemplate.update("UPDATE match SET status = 'RECRUITING', recruitment_deadline = ? WHERE id = ?",
				Timestamp.from(startsAt.minus(1, ChronoUnit.DAYS)), match.getId());
	}

	@AfterEach
	void tearDown() {
		jdbcTemplate.update("DELETE FROM notification WHERE match_id = ?", match.getId());
		jdbcTemplate.update("DELETE FROM match_application WHERE match_id = ?", match.getId());
		jdbcTemplate.update("DELETE FROM match WHERE id = ?", match.getId());
		jdbcTemplate.update("DELETE FROM court_slot WHERE id = ?", match.getCourtSlot().getId());
		jdbcTemplate.update("DELETE FROM court WHERE id = ?", match.getCourtSlot().getCourt().getId());
		userIds.forEach(id -> jdbcTemplate.update("DELETE FROM users WHERE id = ?", id));
	}

	@Test
	void listingPaymentsRecordsEveryMemberOnThePage() throws Exception {
		User reporter = activeUser(Gender.FEMALE);
		long reportedId = reportedApplication(reporter);
		User accepted = activeUser(Gender.MALE);
		long acceptedId = acceptedApplication(accepted);
		Instant before = clock.instant().truncatedTo(ChronoUnit.MICROS);

		admin(get("/api/v1/admin/payments"), ADMIN_IP).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items.length()").value(2));

		List<Map<String, Object>> logs = accessLogs();
		assertThat(logs).hasSize(2).allSatisfy(log -> assertThat(log)
				.containsEntry("admin_user_id", admin.getId())
				.containsEntry("ip_address", ADMIN_IP)
				.containsEntry("action", "PAYMENT_LIST_VIEW"));
		assertThat(logs.get(0)).containsEntry("target_user_id", reporter.getId())
				.containsEntry("match_application_id", reportedId);
		assertThat(logs.get(1)).containsEntry("target_user_id", accepted.getId())
				.containsEntry("match_application_id", acceptedId);
		assertThat(logs.get(0).get("accessed_at")).isEqualTo(logs.get(1).get("accessed_at"));
		assertThat(((Timestamp) logs.get(0).get("accessed_at")).toInstant())
				.isBetween(before, clock.instant());
	}

	@Test
	void anEmptyListLeavesNoRecord() throws Exception {
		admin(get("/api/v1/admin/payments"), ADMIN_IP).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items").isEmpty());

		assertThat(accessLogs()).isEmpty();
	}

	@Test
	void listingPaymentsDoesNotRecordMembersOutsideThePage() throws Exception {
		reportedApplication(activeUser(Gender.FEMALE));
		long secondId = reportedApplication(activeUser(Gender.FEMALE));

		admin(get("/api/v1/admin/payments").param("page", "1").param("size", "1"), ADMIN_IP)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(2));

		assertThat(accessLogs()).singleElement()
				.satisfies(log -> assertThat(log).containsEntry("match_application_id", secondId));
	}

	@Test
	void confirmingAPaymentIsRecordedOnce() throws Exception {
		User applicant = activeUser(Gender.MALE);
		long applicationId = reportedApplication(applicant);

		process("confirm", applicationId, LONGEST_IP).andExpect(status().isOk());
		process("confirm", applicationId, LONGEST_IP).andExpect(status().isConflict());

		assertOnlyRecord("PAYMENT_CONFIRM", LONGEST_IP, applicant, applicationId);
	}

	@ParameterizedTest
	@CsvSource({ "PT1M, PAYMENT_PENDING", "PT-1M, EXPIRED" })
	void rejectingAPaymentIsRecorded(Duration untilDue, String nextStatus) throws Exception {
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = reportedApplication(applicant);
		jdbcTemplate.update("UPDATE match_application SET payment_due_at = ? WHERE id = ?",
				Timestamp.from(clock.instant().plus(untilDue)), applicationId);

		process("reject", applicationId, ADMIN_IP).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value(nextStatus));

		assertOnlyRecord("PAYMENT_REJECT", ADMIN_IP, applicant, applicationId);
	}

	@Test
	void theRecordIsCancelledTogetherWithTheProcessing() {
		long applicationId = reportedApplication(activeUser(Gender.FEMALE));

		transaction.executeWithoutResult(status -> {
			matchPaymentService.confirm(admin.getId(), ADMIN_IP, applicationId);
			status.setRollbackOnly();
		});

		assertNoRecord(applicationId);
	}

	@ParameterizedTest
	@ValueSource(strings = { "confirm", "reject" })
	void missingApplicationsLeaveNoRecord(String action) throws Exception {
		process(action, Long.MAX_VALUE, ADMIN_IP).andExpect(status().isNotFound());

		assertNoRecord(Long.MAX_VALUE);
	}

	@Test
	void rejectingAnUnreportedPaymentLeavesNoRecord() throws Exception {
		long applicationId = acceptedApplication(activeUser(Gender.FEMALE));

		process("reject", applicationId, ADMIN_IP).andExpect(status().isConflict());

		assertNoRecord(applicationId);
	}

	@Test
	void listingWithAnInvalidPageSizeLeavesNoRecord() throws Exception {
		long applicationId = reportedApplication(activeUser(Gender.FEMALE));

		admin(get("/api/v1/admin/payments").param("size", "51"), ADMIN_IP).andExpect(status().isBadRequest());

		assertNoRecord(applicationId);
	}

	@Test
	void listingAsAMemberLeavesNoRecord() throws Exception {
		long applicationId = reportedApplication(activeUser(Gender.FEMALE));

		mvc.perform(get("/api/v1/admin/payments").header("Authorization", bearer(host, LoginTarget.SERVICE)))
				.andExpect(status().isUnauthorized());

		assertNoRecord(applicationId);
	}

	@ParameterizedTest
	@ValueSource(strings = { "confirm", "reject" })
	void processingAsAMemberLeavesNoRecord(String action) throws Exception {
		long applicationId = reportedApplication(activeUser(Gender.FEMALE));

		mvc.perform(post("/api/v1/admin/payments/{id}/" + action, applicationId).header("Origin", ADMIN_ORIGIN)
				.header("Authorization", bearer(host, LoginTarget.SERVICE))).andExpect(status().isUnauthorized());

		assertNoRecord(applicationId);
	}

	@ParameterizedTest
	@ValueSource(strings = { "confirm", "reject" })
	void processingWithoutTheAdminOriginLeavesNoRecord(String action) throws Exception {
		long applicationId = reportedApplication(activeUser(Gender.FEMALE));

		admin(post("/api/v1/admin/payments/{id}/" + action, applicationId), ADMIN_IP)
				.andExpect(status().isForbidden());

		assertNoRecord(applicationId);
	}

	@Test
	void nothingIsShownWhenTheRecordCannotBeSaved() throws Exception {
		long applicationId = reportedApplication(activeUser(Gender.FEMALE));

		admin(get("/api/v1/admin/payments"), TOO_LONG_IP).andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.result").doesNotExist());

		assertNoRecord(applicationId);
	}

	@ParameterizedTest
	@ValueSource(strings = { "confirm", "reject" })
	void nothingIsProcessedWhenTheRecordCannotBeSaved(String action) throws Exception {
		long applicationId = reportedApplication(activeUser(Gender.FEMALE));

		process(action, applicationId, TOO_LONG_IP).andExpect(status().isInternalServerError());

		assertThat(jdbcTemplate.queryForObject("SELECT status FROM match_application WHERE id = ?", String.class,
				applicationId)).isEqualTo("PAYMENT_REPORTED");
		assertNoRecord(applicationId);
	}

	@ParameterizedTest
	@ValueSource(strings = { "UPDATE admin_access_log SET ip_address = '127.0.0.1'", "DELETE FROM admin_access_log",
			"TRUNCATE admin_access_log" })
	void recordsCannotBeChangedOrDeleted(String sql) throws Exception {
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = reportedApplication(applicant);
		process("confirm", applicationId, ADMIN_IP).andExpect(status().isOk());

		assertThatThrownBy(() -> jdbcTemplate.update(sql)).isInstanceOf(DataAccessException.class)
				.hasMessageContaining("append-only");

		assertOnlyRecord("PAYMENT_CONFIRM", ADMIN_IP, applicant, applicationId);
	}

	@Test
	void recordsTheAddressAppendedByTheProxyInsteadOfTheOneTheClientSent() throws Exception {
		reportedApplication(activeUser(Gender.FEMALE));

		HttpResponse<String> response = HttpClient.newHttpClient().send(
				HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/admin/payments"))
						.header("Authorization", bearer(admin, LoginTarget.ADMIN))
						.header("X-Forwarded-For", "198.51.100.1, " + ADMIN_IP)
						.build(),
				HttpResponse.BodyHandlers.ofString());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(accessLogs()).singleElement()
				.satisfies(log -> assertThat(log).containsEntry("ip_address", ADMIN_IP));
	}

	private long acceptedApplication(User applicant) {
		long applicationId = matchApplicationService.apply(applicant.getId(), match.getId()).applicationId();
		matchApplicationService.accept(host.getId(), match.getId(), applicationId);
		return applicationId;
	}

	private long reportedApplication(User applicant) {
		long applicationId = acceptedApplication(applicant);
		matchPaymentService.submitPaymentInfo(applicant.getId(), applicationId,
				new MatchApplicationPaymentInfoRequest("홍길동", "01012345678", true, true, true, true));
		matchPaymentService.report(applicant.getId(), applicationId);
		return applicationId;
	}

	private ResultActions process(String action, long applicationId, String ipAddress) throws Exception {
		return admin(post("/api/v1/admin/payments/{id}/" + action, applicationId).header("Origin", ADMIN_ORIGIN),
				ipAddress);
	}

	private ResultActions admin(MockHttpServletRequestBuilder request, String ipAddress) throws Exception {
		return mvc.perform(request.header("Authorization", bearer(admin, LoginTarget.ADMIN)).with(raw -> {
			raw.setRemoteAddr(ipAddress);
			return raw;
		}));
	}

	private String bearer(User user, LoginTarget target) {
		return "Bearer " + sessions.login(user.getId(), target).accessToken();
	}

	private User activeUser(Gender gender) {
		User saved = userRepository.save(EntityFixtures.user(entityManager,
				"u" + UUID.randomUUID().toString().replace("-", "").substring(0, 11), gender));
		userIds.add(saved.getId());
		return saved;
	}

	private void assertOnlyRecord(String action, String ipAddress, User applicant, long applicationId) {
		assertThat(accessLogs()).singleElement().satisfies(log -> assertThat(log)
				.containsEntry("action", action)
				.containsEntry("ip_address", ipAddress)
				.containsEntry("target_user_id", applicant.getId())
				.containsEntry("match_application_id", applicationId));
	}

	private void assertNoRecord(long applicationId) {
		assertThat(jdbcTemplate.queryForObject(
				"SELECT count(*) FROM admin_access_log WHERE match_application_id = ? OR admin_user_id IN (?, ?)",
				Long.class, applicationId, admin.getId(), host.getId())).isZero();
	}

	private List<Map<String, Object>> accessLogs() {
		return jdbcTemplate.queryForList("SELECT * FROM admin_access_log WHERE admin_user_id = ? ORDER BY id",
				admin.getId());
	}
}
