package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.court.repository.CourtSlotRepository;
import com.rallit.domain.match.dto.request.MatchApplicationPaymentInfoRequest;
import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.dto.request.MatchProposalCreateRequest;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchCancelReason;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.exception.MatchApplicationErrorStatus;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.service.MatchApplicationExpiry;
import com.rallit.domain.match.service.MatchApplicationService;
import com.rallit.domain.match.service.MatchCancellationService;
import com.rallit.domain.match.service.MatchFollowUpService;
import com.rallit.domain.match.service.MatchPaymentService;
import com.rallit.domain.match.service.MatchProposalService;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.AgeGroup;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
class MatchPaymentIntegrationTest extends IntegrationTestSupport {

	private static final String ADMIN_ORIGIN = "https://admin.rallit.co.kr";

	private static final String PAYMENT_INFO = """
			{"name":"  홍길동  ","phone":"01012345678","privacyAgreed":true,"thirdPartyAgreed":true,
			"paymentTermsAgreed":true,"refundPolicyAgreed":true}
			""";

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
	private MatchCancellationService matchCancellationService;

	@Autowired
	private MatchFollowUpService matchFollowUpService;

	@Autowired
	private MatchProposalService matchProposalService;

	@Autowired
	private MatchApplicationExpiry matchApplicationExpiry;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private HikariDataSource dataSource;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private Clock clock;

	private final ExecutorService executor = Executors.newFixedThreadPool(4);

	private final List<Long> userIds = new ArrayList<>();

	private final List<Long> courtIds = new ArrayList<>();

	private final List<Long> matchIds = new ArrayList<>();

	private User host;

	private User admin;

	@AfterEach
	void tearDown() {
		executor.shutdownNow();
		for (String table : List.of("notification", "match_proposal", "match_application")) {
			matchIds.forEach(id -> jdbcTemplate.update("DELETE FROM " + table + " WHERE match_id = ?", id));
		}
		matchIds.forEach(id -> jdbcTemplate.update("DELETE FROM match WHERE id = ?", id));
		courtIds.forEach(id -> jdbcTemplate.update("DELETE FROM court_slot WHERE court_id = ?", id));
		courtIds.forEach(id -> jdbcTemplate.update("DELETE FROM court WHERE id = ?", id));
		userIds.forEach(id -> jdbcTemplate.update("DELETE FROM users WHERE id = ?", id));
	}

	@Test
	void applicantSubmitsPaymentInfoAndChangesDepositorNameWhilePaymentIsPending() throws Exception {
		Match match = recruitingMatch(1, 2);
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = acceptedApplication(applicant, match);
		User late = activeUser(Gender.FEMALE);
		long lateId = acceptedApplication(late, match);
		User waiting = activeUser(Gender.MALE);
		long waitingId = apply(waiting, match);
		jdbcTemplate.update("UPDATE match_application SET payment_due_at = ? WHERE id = ?",
				Timestamp.from(clock.instant().minus(1, ChronoUnit.MINUTES)), lateId);

		for (String invalid : List.of(
				PAYMENT_INFO.replace("  홍길동  ", " "),
				PAYMENT_INFO.replace("  홍길동  ", "가".repeat(21)),
				PAYMENT_INFO.replace("  홍길동  ", "홍\\u0000길동"),
				PAYMENT_INFO.replace("  홍길동  ", "홍\\n길동"),
				PAYMENT_INFO.replace("01012345678", "010-1234-5678"),
				PAYMENT_INFO.replace("01012345678", "0212345678"),
				PAYMENT_INFO.replace("\"privacyAgreed\":true", "\"privacyAgreed\":false"),
				PAYMENT_INFO.replace("\"thirdPartyAgreed\":true,", ""),
				PAYMENT_INFO.replace("\"paymentTermsAgreed\":true", "\"paymentTermsAgreed\":false"),
				PAYMENT_INFO.replace(",\"refundPolicyAgreed\":true", ""))) {
			submitPaymentInfo(applicant, applicationId, invalid)
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("COMMON400"));
		}
		changeDepositorName(applicant, applicationId, "홍길동")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_INFO_REQUIRED"));
		submitPaymentInfo(activeUser(Gender.FEMALE), applicationId, PAYMENT_INFO)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("APPLICATION_NOT_FOUND"));
		mvc.perform(post("/api/v1/applications/{id}/payment-info", applicationId)
						.contentType(MediaType.APPLICATION_JSON).content(PAYMENT_INFO))
				.andExpect(status().isUnauthorized());
		mvc.perform(put("/api/v1/applications/{id}/depositor-name", applicationId)
						.contentType(MediaType.APPLICATION_JSON).content("{\"depositorName\":\"홍길동\"}"))
				.andExpect(status().isUnauthorized());
		assertThat(applicationRow(applicationId)).containsEntry("payer_name", null)
				.containsEntry("payment_agreed_at", null);

		submitPaymentInfo(applicant, applicationId, PAYMENT_INFO)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("PAYMENT_PENDING"))
				.andExpect(jsonPath("$.result.depositorName").value("홍길동"));
		for (String invalid : List.of(" ", "홍\\u0000길동", "홍\\n길동")) {
			changeDepositorName(applicant, applicationId, invalid)
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("COMMON400"));
		}
		changeDepositorName(applicant, applicationId, " 홍길동(엄마) ")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.depositorName").value("홍길동(엄마)"));

		Map<String, Object> row = applicationRow(applicationId);
		assertThat(row).containsEntry("payer_name", "홍길동").containsEntry("payer_phone", "01012345678")
				.containsEntry("depositor_name", "홍길동(엄마)")
				.hasEntrySatisfying("payment_agreed_at", agreedAt -> assertThat(agreedAt).isNotNull());
		mvc.perform(get("/api/v1/applications/{id}", applicationId).header("Authorization", bearer(applicant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.payment.payerName").value("홍길동"))
				.andExpect(jsonPath("$.result.payment.depositorName").value("홍길동(엄마)"));
		submitPaymentInfo(late, lateId, PAYMENT_INFO)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_DUE_PASSED"));
		submitPaymentInfo(waiting, waitingId, PAYMENT_INFO)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"));
		reportPayment(applicant, applicationId).andExpect(status().isOk());
		changeDepositorName(applicant, applicationId, "홍길동")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"));
		submitPaymentInfo(applicant, applicationId, PAYMENT_INFO)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"));
		assertThat(applicationRow(applicationId).get("depositor_name")).isEqualTo("홍길동(엄마)");
	}

	@Test
	void applicantReportsPaymentOnlyAfterPaymentInfoWhilePaymentIsPendingAndBeforeDue() throws Exception {
		Match match = recruitingMatch(1, 2);
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = acceptedApplication(applicant, match);
		User late = activeUser(Gender.FEMALE);
		long lateId = paymentInfoSubmitted(late, match);
		User waiting = activeUser(Gender.MALE);
		long waitingId = apply(waiting, match);
		jdbcTemplate.update("UPDATE match_application SET payment_due_at = ? WHERE id = ?",
				Timestamp.from(clock.instant().minus(1, ChronoUnit.MINUTES)), lateId);

		reportPayment(activeUser(Gender.FEMALE), applicationId)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("APPLICATION_NOT_FOUND"));
		mvc.perform(post("/api/v1/applications/{id}/report-payment", applicationId))
				.andExpect(status().isUnauthorized());
		reportPayment(applicant, applicationId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_INFO_REQUIRED"));
		submitPaymentInfo(applicant, applicationId, PAYMENT_INFO).andExpect(status().isOk());
		reportPayment(applicant, applicationId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.depositorName").value("홍길동"))
				.andExpect(jsonPath("$.result.applicationId").value(applicationId))
				.andExpect(jsonPath("$.result.status").value("PAYMENT_REPORTED"))
				.andExpect(jsonPath("$.result.paymentDueAt").isString())
				.andExpect(jsonPath("$.result.paymentReportedAt").isString())
				.andExpect(jsonPath("$.result.paymentConfirmedAt").doesNotExist());
		reportPayment(applicant, applicationId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"));
		reportPayment(late, lateId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_DUE_PASSED"));
		reportPayment(waiting, waitingId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"));

		assertThat(applicationRow(applicationId).get("payment_reported_at")).isNotNull();
		assertThat(applicationRow(lateId)).containsEntry("status", "PAYMENT_PENDING")
				.containsEntry("payment_reported_at", null);
		assertThat(applicationStatus(waitingId)).isEqualTo("PENDING");
	}

	@Test
	void reportedApplicationStillBlocksAnotherActiveApplicationOfTheSameUser() throws Exception {
		Match match = recruitingMatch(1, 2);
		User applicant = activeUser(Gender.FEMALE);
		reportedApplication(applicant, match);

		assertThat(catchThrowable(() -> apply(applicant, match))).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchApplicationErrorStatus.APPLICATION_DUPLICATED));
		assertThatThrownBy(() -> jdbcTemplate.update("""
				INSERT INTO match_application (match_id, applicant_user_id, applicant_gender, status,
				    refund_policy_agreed_at, accept_due_at, created_at, updated_at)
				VALUES (?, ?, 'FEMALE', 'PENDING', now(), now() + interval '1 hour', now(), now())
				""", match.getId(), applicant.getId())).isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void adminListsReportedPaymentsBeforePendingOnes() throws Exception {
		Match match = recruitingMatch(1, 2);
		User reporter = activeUser(Gender.FEMALE);
		long pendingId = acceptedApplication(activeUser(Gender.MALE), match);
		long reportedId = reportedApplication(reporter, match);
		apply(activeUser(Gender.FEMALE), match);

		admin(get("/api/v1/admin/payments"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.items[*].applicationId",
						contains((int) reportedId, (int) pendingId)))
				.andExpect(jsonPath("$.result.items[0].status").value("PAYMENT_REPORTED"))
				.andExpect(jsonPath("$.result.items[0].depositorName").value("홍길동"))
				.andExpect(jsonPath("$.result.items[0].payerName").value("홍길동"))
				.andExpect(jsonPath("$.result.items[0].payerPhone").value("01012345678"))
				.andExpect(jsonPath("$.result.items[0].amount").value(3500))
				.andExpect(jsonPath("$.result.items[0].applicantUserId").value(reporter.getId()))
				.andExpect(jsonPath("$.result.items[0].applicantNickname").value(reporter.getNickname()))
				.andExpect(jsonPath("$.result.items[0].matchId").value(match.getId()))
				.andExpect(jsonPath("$.result.items[0].courtName").value("장충테니스장"))
				.andExpect(jsonPath("$.result.items[0].paymentReportedAt").isString())
				.andExpect(jsonPath("$.result.items[1].status").value("PAYMENT_PENDING"))
				.andExpect(jsonPath("$.result.items[1].depositorName").doesNotExist())
				.andExpect(jsonPath("$.result.items[1].paymentReportedAt").doesNotExist());
		admin(get("/api/v1/admin/payments").param("size", "51")).andExpect(status().isBadRequest());
	}

	@Test
	void paymentEndpointsForAdminRequireAdminSession() throws Exception {
		Match match = recruitingMatch(1, 2);
		long applicationId = reportedApplication(activeUser(Gender.FEMALE), match);
		String service = "Bearer " + sessions.login(host.getId(), LoginTarget.SERVICE).accessToken();

		mvc.perform(get("/api/v1/admin/payments")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/v1/admin/payments").header("Authorization", service))
				.andExpect(status().isUnauthorized());
		for (String action : List.of("confirm", "reject")) {
			mvc.perform(post("/api/v1/admin/payments/{id}/" + action, applicationId)
							.header("Authorization", service).header("Origin", ADMIN_ORIGIN))
					.andExpect(status().isUnauthorized());
		}

		assertThat(applicationStatus(applicationId)).isEqualTo("PAYMENT_REPORTED");
	}

	@Test
	void confirmingPaymentConfirmsParticipantAndExpiresTheRestOfTheFilledGender() throws Exception {
		Match match = recruitingMatch(1, 2);
		long unpaidMaleId = acceptedApplication(activeUser(Gender.MALE), match);
		long pendingMaleId = apply(activeUser(Gender.MALE), match);
		long maleId = reportedApplication(activeUser(Gender.MALE), match);
		User female = activeUser(Gender.FEMALE);
		long femaleId = reportedApplication(female, match);
		long otherFemaleId = acceptedApplication(activeUser(Gender.FEMALE), match);
		Instant before = clock.instant().truncatedTo(ChronoUnit.MICROS);

		confirmPayment(maleId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.applicationId").value(maleId))
				.andExpect(jsonPath("$.result.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.paymentConfirmedAt").isString());
		confirmPayment(femaleId).andExpect(status().isOk());

		Map<String, Object> confirmed = applicationRow(maleId);
		assertThat(((Timestamp) confirmed.get("payment_confirmed_at")).toInstant()).isAfterOrEqualTo(before);
		assertThat(confirmed.get("payment_confirmed_by_user_id")).isEqualTo(admin.getId());
		for (long expiredId : List.of(unpaidMaleId, pendingMaleId)) {
			assertThat(applicationRow(expiredId)).containsEntry("status", "EXPIRED")
					.hasEntrySatisfying("closed_at", closedAt -> assertThat(closedAt).isNotNull());
		}
		assertThat(applicationStatus(otherFemaleId)).isEqualTo("PAYMENT_PENDING");
		assertThat(matchStatus(match)).isEqualTo("RECRUITING");
		mvc.perform(get("/api/v1/applications/{id}", femaleId).header("Authorization", bearer(female)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.paymentConfirmedAt").isString())
				.andExpect(jsonPath("$.result.payment").doesNotExist());
		for (long applicationId : List.of(maleId, unpaidMaleId)) {
			confirmPayment(applicationId)
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("PAYMENT_NOT_AWAITING"));
		}
		confirmPayment(Long.MAX_VALUE)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("APPLICATION_NOT_FOUND"));
	}

	@Test
	void confirmingTheLastSeatConfirmsTheMatch() throws Exception {
		Match match = recruitingMatch(1, 1);
		User male = activeUser(Gender.MALE);
		long maleId = acceptedApplication(male, match);
		User refunded = activeUser(Gender.FEMALE);
		long refundedId = paymentInfoSubmitted(refunded, match);
		User female = activeUser(Gender.FEMALE);
		long femaleId = reportedApplication(female, match);
		matchPaymentService.report(refunded.getId(), refundedId);
		long proposalId = matchProposalService.propose(host.getId(),
				new MatchProposalCreateRequest(activeUser(Gender.MALE).getId(), match.getId(), null, null)).proposalId();

		confirmPayment(maleId).andExpect(status().isOk());
		assertThat(matchStatus(match)).isEqualTo("RECRUITING");
		confirmPayment(femaleId).andExpect(status().isOk());

		Map<String, Object> row = jdbcTemplate.queryForMap(
				"SELECT status, confirmed_at, confirmation_type FROM match WHERE id = ?", match.getId());
		assertThat(row.get("status")).isEqualTo("CONFIRMED");
		assertThat(row.get("confirmed_at")).isNotNull();
		assertThat(row.get("confirmation_type")).isEqualTo("FILLED");
		assertThat(applicationRow(refundedId)).containsEntry("status", "EXPIRED")
				.hasEntrySatisfying("payment_reported_at", reportedAt -> assertThat(reportedAt).isNotNull());
		assertThat(jdbcTemplate.queryForObject("SELECT status FROM match_proposal WHERE id = ?", String.class,
				proposalId)).isEqualTo("EXPIRED");
		assertThat(notificationTypes(male)).contains("PARTICIPATION_CONFIRMED", "MATCH_CONFIRMED");
		assertThat(notificationTypes(female)).contains("PARTICIPATION_CONFIRMED", "MATCH_CONFIRMED");
		assertThat(notificationTypes(refunded)).doesNotContain("PARTICIPATION_CONFIRMED", "MATCH_CONFIRMED");
		mvc.perform(get("/api/v1/host/matches/{matchId}/applications", match.getId())
						.header("Authorization", bearer(host)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.match.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.recruitment.currentParticipantCount").value(3))
				.andExpect(jsonPath("$.result.recruitment.recruitmentFilled").value(true));
	}

	@Test
	void confirmingPaymentIsRefusedWhenTheMatchIsNotRecruitingHasStartedOrHasNoSeat() throws Exception {
		Match canceled = recruitingMatch(1, 2);
		long canceledId = reportedApplication(activeUser(Gender.FEMALE), canceled);
		jdbcTemplate.update("UPDATE match SET status = 'CANCELED' WHERE id = ?", canceled.getId());
		Match started = recruitingMatch(1, 2);
		long startedId = reportedApplication(activeUser(Gender.FEMALE), started);
		Instant startsAt = clock.instant().minus(1, ChronoUnit.MINUTES);
		jdbcTemplate.update("""
				UPDATE court_slot SET starts_at = ?, ends_at = ?
				WHERE id = (SELECT court_slot_id FROM match WHERE id = ?)
				""", Timestamp.from(startsAt), Timestamp.from(startsAt.plus(2, ChronoUnit.HOURS)), started.getId());
		Match full = recruitingMatch(1, 1);
		long fullId = acceptedApplication(activeUser(Gender.FEMALE), full);
		long takenId = apply(activeUser(Gender.FEMALE), full);
		jdbcTemplate.update("UPDATE match_application SET status = 'CONFIRMED' WHERE id = ?", takenId);

		confirmPayment(canceledId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_RECRUITING"));
		confirmPayment(startedId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_CONFIRM_CLOSED"));
		confirmPayment(fullId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SEAT_UNAVAILABLE"));

		for (long applicationId : List.of(canceledId, startedId)) {
			assertThat(applicationStatus(applicationId)).isEqualTo("PAYMENT_REPORTED");
		}
		assertThat(applicationStatus(fullId)).isEqualTo("PAYMENT_PENDING");
	}

	@Test
	void rejectingAReportReturnsToPaymentPendingBeforeDueAndExpiresAfter() throws Exception {
		Match match = recruitingMatch(1, 2);
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = reportedApplication(applicant, match);
		long lateId = reportedApplication(activeUser(Gender.FEMALE), match);
		Timestamp passedDue = Timestamp.from(clock.instant().minus(1, ChronoUnit.MINUTES));
		jdbcTemplate.update("UPDATE match_application SET payment_due_at = ? WHERE id = ?", passedDue, lateId);

		rejectReport(applicationId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("PAYMENT_PENDING"))
				.andExpect(jsonPath("$.result.paymentReportedAt").doesNotExist());
		rejectReport(lateId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("EXPIRED"));
		rejectReport(applicationId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_NOT_REPORTED"));

		assertThat(applicationRow(applicationId)).containsEntry("status", "PAYMENT_PENDING")
				.containsEntry("payment_reported_at", null).containsEntry("closed_at", null);
		assertThat(applicationRow(lateId)).containsEntry("status", "EXPIRED")
				.containsEntry("payment_reported_at", null)
				.hasEntrySatisfying("closed_at", closedAt -> assertThat((Timestamp) closedAt).isAfter(passedDue));
		reportPayment(applicant, applicationId).andExpect(status().isOk());
	}

	@Test
	void expiredApplicantsAreToldWhyTheirApplicationExpired() throws Exception {
		Match match = recruitingMatch(1, 2);
		User filledOut = activeUser(Gender.MALE);
		long filledOutId = acceptedApplication(filledOut, match);
		User unpaid = activeUser(Gender.FEMALE);
		long unpaidId = reportedApplication(unpaid, match);
		jdbcTemplate.update("UPDATE match_application SET payment_due_at = ? WHERE id = ?",
				Timestamp.from(clock.instant().minus(1, ChronoUnit.MINUTES)), unpaidId);

		confirmPayment(acceptedApplication(activeUser(Gender.MALE), match)).andExpect(status().isOk());
		rejectReport(unpaidId).andExpect(status().isOk());

		assertThat(applicationStatus(filledOutId)).isEqualTo("EXPIRED");
		assertThat(notificationTitles(filledOut, "APPLICATION_EXPIRED"))
				.containsExactly("모집 인원이 다 차서 신청이 만료됐어요");
		assertThat(notificationTitles(unpaid, "APPLICATION_EXPIRED"))
				.containsExactly("입금이 확인되지 않아 신청이 만료됐어요");
		applicationDetail(filledOut, filledOutId)
				.andExpect(jsonPath("$.result.status").value("EXPIRED"))
				.andExpect(jsonPath("$.result.expiration.reason").value("RECRUITMENT_FILLED"))
				.andExpect(jsonPath("$.result.expiration.expiredAt").value(closedAt(filledOutId).toString()))
				.andExpect(jsonPath("$.result.expiration.paymentReportedAt").doesNotExist());
		applicationDetail(unpaid, unpaidId)
				.andExpect(jsonPath("$.result.status").value("EXPIRED"))
				.andExpect(jsonPath("$.result.expiration.reason").value("PAYMENT_NOT_RECEIVED"))
				.andExpect(jsonPath("$.result.expiration.expiredAt").value(closedAt(unpaidId).toString()))
				.andExpect(jsonPath("$.result.expiration.paymentReportedAt").doesNotExist());
	}

	@Test
	void confirmingAPendingPaymentIsRefusedAfterTheDueButAReportedOneIsNot() throws Exception {
		Match match = recruitingMatch(1, 2);
		long pendingId = acceptedApplication(activeUser(Gender.FEMALE), match);
		long reportedId = reportedApplication(activeUser(Gender.FEMALE), match);
		jdbcTemplate.update("UPDATE match_application SET payment_due_at = ? WHERE id IN (?, ?)",
				Timestamp.from(clock.instant()), pendingId, reportedId);

		confirmPayment(pendingId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_DUE_PASSED"));
		confirmPayment(reportedId).andExpect(status().isOk());

		assertThat(applicationStatus(pendingId)).isEqualTo("PAYMENT_PENDING");
		assertThat(applicationStatus(reportedId)).isEqualTo("CONFIRMED");
	}

	@Test
	void expiryWaitingOnAReportJustBeforeTheDueKeepsTheReport() throws Exception {
		Match match = recruitingMatch(1, 2);
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = paymentInfoSubmitted(applicant, match);
		Instant dueAt = clock.instant().plus(2, ChronoUnit.SECONDS);
		jdbcTemplate.update("UPDATE match_application SET payment_due_at = ? WHERE id = ?", Timestamp.from(dueAt),
				applicationId);
		CountDownLatch reported = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchPaymentService.report(applicant.getId(), applicationId);
					reported.countDown();
					await(release);
				}));
		assertThat(reported.await(30, TimeUnit.SECONDS)).isTrue();
		Thread.sleep(Math.max(0, Duration.between(clock.instant(), dueAt).toMillis()) + 50);
		Future<?> expiring = executor.submit(() -> matchApplicationExpiry.expire(match.getId()));
		awaitBlockedOnLock();
		assertThat(expiring).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);
		expiring.get(30, TimeUnit.SECONDS);

		assertThat(applicationRow(applicationId)).containsEntry("status", "PAYMENT_REPORTED")
				.hasEntrySatisfying("payment_reported_at", reportedAt -> assertThat(reportedAt).isNotNull());
		assertThat(notificationTypes(applicant)).doesNotContain("APPLICATION_EXPIRED");
	}

	@Test
	void rejectingAReportIsRefusedAfterTheMatchStartsAndKeepsTheReport() throws Exception {
		Match match = recruitingMatch(1, 2);
		long applicationId = reportedApplication(activeUser(Gender.FEMALE), match);
		Map<String, Object> reportedRow = applicationRow(applicationId);
		Instant startsAt = clock.instant().minus(1, ChronoUnit.MINUTES);
		jdbcTemplate.update("""
				UPDATE court_slot SET starts_at = ?, ends_at = ?
				WHERE id = (SELECT court_slot_id FROM match WHERE id = ?)
				""", Timestamp.from(startsAt), Timestamp.from(startsAt.plus(2, ChronoUnit.HOURS)), match.getId());

		rejectReport(applicationId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_REJECT_CLOSED"));

		assertThat(applicationRow(applicationId)).isEqualTo(reportedRow);
	}

	@Test
	void participantCancelReopensConfirmedMatchOnlyBeforeRecruitmentDeadline() throws Exception {
		Match reopened = recruitingMatch(1, 1);
		User leaving = activeUser(Gender.MALE);
		long leavingId = confirmedApplication(leaving, reopened);
		confirmedApplication(activeUser(Gender.FEMALE), reopened);
		Match closed = recruitingMatch(1, 1);
		User late = activeUser(Gender.MALE);
		long lateId = confirmedApplication(late, closed);
		confirmedApplication(activeUser(Gender.FEMALE), closed);
		jdbcTemplate.update("UPDATE match SET recruitment_deadline = ? WHERE id = ?",
				Timestamp.from(clock.instant().minus(1, ChronoUnit.MINUTES)), closed.getId());

		for (var viewer : Map.of(leaving, reopened, late, closed).entrySet()) {
			detail(viewer.getKey(), viewer.getValue()).andExpect(status().isOk())
					.andExpect(jsonPath("$.result.matchStatus").value("CONFIRMED"));
		}

		cancel(leaving, leavingId).andExpect(status().isOk());
		cancel(late, lateId).andExpect(status().isOk());

		detail(leaving, reopened).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.matchStatus").value("RECRUITING"))
				.andExpect(jsonPath("$.result.canApply").value(true));
		detail(late, closed).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));
		assertThat(jdbcTemplate.queryForMap("SELECT status, confirmed_at, confirmation_type FROM match WHERE id = ?",
				reopened.getId()))
				.containsEntry("status", "RECRUITING").containsEntry("confirmed_at", null)
				.containsEntry("confirmation_type", null);
		assertThat(matchStatus(closed)).isEqualTo("CONFIRMED");
		confirmedApplication(activeUser(Gender.MALE), reopened);
		assertThat(matchStatus(reopened)).isEqualTo("CONFIRMED");
	}

	@Test
	void concurrentPaymentConfirmsForTheLastSeatAllowOnlyOne() throws Exception {
		Match match = recruitingMatch(1, 1);
		List<Long> applicationIds = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			applicationIds.add(acceptedApplication(activeUser(Gender.FEMALE), match));
		}
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Throwable>> results = new ArrayList<>();
		for (Long applicationId : applicationIds) {
			results.add(executor.submit(() -> {
				start.await();
				return catchThrowable(() -> matchPaymentService.confirm(admin.getId(), "127.0.0.1", applicationId));
			}));
		}
		start.countDown();

		List<Throwable> failures = new ArrayList<>();
		for (Future<Throwable> result : results) {
			Throwable failure = result.get(30, TimeUnit.SECONDS);
			if (failure != null) {
				failures.add(failure);
			}
		}

		assertThat(failures).hasSize(3).allSatisfy(failure -> assertThat(failure)
				.isInstanceOfSatisfying(GeneralException.class, exception -> assertThat(exception.getCode())
						.isEqualTo(MatchApplicationErrorStatus.PAYMENT_NOT_AWAITING)));
		assertThat(applicationIds.stream().map(this::applicationStatus).toList())
				.containsExactlyInAnyOrder("CONFIRMED", "EXPIRED", "EXPIRED", "EXPIRED");
	}

	@Test
	void concurrentReportsForTheLastSeatGiveItToOnlyOneAndKeepTheOthersReport() throws Exception {
		Match match = recruitingMatch(1, 1);
		List<User> applicants = new ArrayList<>();
		List<Long> applicationIds = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			User applicant = activeUser(Gender.FEMALE);
			applicants.add(applicant);
			applicationIds.add(paymentInfoSubmitted(applicant, match));
		}
		CountDownLatch start = new CountDownLatch(1);
		List<Future<?>> results = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			long applicantId = applicants.get(i).getId();
			long applicationId = applicationIds.get(i);
			results.add(executor.submit(() -> {
				start.await();
				return matchPaymentService.report(applicantId, applicationId);
			}));
		}
		start.countDown();
		for (Future<?> result : results) {
			result.get(30, TimeUnit.SECONDS);
		}

		assertThat(applicationIds.stream().map(this::applicationStatus).toList())
				.containsExactlyInAnyOrder("PAYMENT_REPORTED", "EXPIRED", "EXPIRED", "EXPIRED");
		assertThat(applicationIds).allSatisfy(applicationId ->
				assertThat(applicationRow(applicationId).get("payment_reported_at")).isNotNull());
	}

	@Test
	void reportAfterTheSeatIsTakenExpiresTheApplicationAndTellsTheApplicant() throws Exception {
		Match match = recruitingMatch(1, 1);
		User late = activeUser(Gender.FEMALE);
		long lateId = paymentInfoSubmitted(late, match);
		long seatedId = reportedApplication(activeUser(Gender.FEMALE), match);

		reportPayment(late, lateId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("EXPIRED"))
				.andExpect(jsonPath("$.result.paymentReportedAt").isString());

		assertThat(applicationStatus(seatedId)).isEqualTo("PAYMENT_REPORTED");
		assertThat(applicationRow(lateId)).containsEntry("status", "EXPIRED")
				.hasEntrySatisfying("closed_at", closedAt -> assertThat(closedAt).isNotNull());
		assertThat(notificationTitles(late, "APPLICATION_EXPIRED")).containsExactly(
				"자리가 먼저 차서 신청이 만료됐어요. 보낸 참가비는 환불해 드려요");
		applicationDetail(late, lateId)
				.andExpect(jsonPath("$.result.status").value("EXPIRED"))
				.andExpect(jsonPath("$.result.expiration.reason").value("RECRUITMENT_FILLED_AFTER_REPORT"))
				.andExpect(jsonPath("$.result.expiration.expiredAt").value(closedAt(lateId).toString()))
				.andExpect(jsonPath("$.result.expiration.paymentReportedAt").isString());
	}

	@Test
	void applicationDetailTellsPendingApplicantsWhetherASeatIsLeft() throws Exception {
		Match match = recruitingMatch(1, 1);
		User waiting = activeUser(Gender.FEMALE);
		long waitingId = paymentInfoSubmitted(waiting, match);
		reportedApplication(activeUser(Gender.MALE), match);
		applicationDetail(waiting, waitingId).andExpect(jsonPath("$.result.payment.seatAvailable").value(true));

		User seated = activeUser(Gender.FEMALE);
		long seatedId = reportedApplication(seated, match);

		applicationDetail(waiting, waitingId).andExpect(jsonPath("$.result.payment.seatAvailable").value(false));
		applicationDetail(seated, seatedId).andExpect(jsonPath("$.result.payment.seatAvailable").doesNotExist());

		rejectReport(seatedId).andExpect(status().isOk());

		applicationDetail(waiting, waitingId).andExpect(jsonPath("$.result.payment.seatAvailable").value(true));
	}

	@Test
	void seatsHeldByReportsKeepTheMatchRecruitingAndReopenWhenAReportIsRejected() throws Exception {
		Match match = recruitingMatch(1, 1);
		User waiting = activeUser(Gender.FEMALE);
		long waitingId = paymentInfoSubmitted(waiting, match);
		long femaleId = reportedApplication(activeUser(Gender.FEMALE), match);
		long maleId = reportedApplication(activeUser(Gender.MALE), match);

		confirmPayment(maleId).andExpect(status().isOk());
		assertThat(matchStatus(match)).isEqualTo("RECRUITING");
		assertThat(applicationStatus(waitingId)).isEqualTo("PAYMENT_PENDING");
		assertThat(catchThrowable(() -> apply(activeUser(Gender.FEMALE), match)))
				.isInstanceOfSatisfying(GeneralException.class, exception -> assertThat(exception.getCode())
						.isEqualTo(MatchApplicationErrorStatus.RECRUITMENT_FULL));

		rejectReport(femaleId).andExpect(status().isOk());
		reportPayment(waiting, waitingId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("PAYMENT_REPORTED"));
		confirmPayment(waitingId).andExpect(status().isOk());

		assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
		assertThat(applicationStatus(femaleId)).isEqualTo("EXPIRED");
	}

	@Test
	void reportsAreConfirmedOrExpiredAfterTheMatchIsConfirmedWithCurrentPlayers() throws Exception {
		Match match = recruitingMatch(1, 3);
		User paid = activeUser(Gender.FEMALE);
		long paidId = reportedApplication(paid, match);
		User missing = activeUser(Gender.FEMALE);
		long missingId = reportedApplication(missing, match);
		User unpaid = activeUser(Gender.FEMALE);
		long unpaidId = acceptedApplication(unpaid, match);
		confirmWithCurrentPlayers(match);
		assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
		assertThat(applicationStatus(paidId)).isEqualTo("PAYMENT_REPORTED");
		applicationDetail(unpaid, unpaidId)
				.andExpect(jsonPath("$.result.status").value("EXPIRED"))
				.andExpect(jsonPath("$.result.expiration.reason").value("CONFIRMED_WITH_CURRENT_PLAYERS"))
				.andExpect(jsonPath("$.result.expiration.expiredAt").value(closedAt(unpaidId).toString()))
				.andExpect(jsonPath("$.result.expiration.paymentReportedAt").doesNotExist());

		confirmPayment(paidId).andExpect(status().isOk()).andExpect(jsonPath("$.result.status").value("CONFIRMED"));
		rejectReport(missingId).andExpect(status().isOk()).andExpect(jsonPath("$.result.status").value("EXPIRED"));

		assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
		assertThat(notificationTypes(paid)).contains("PARTICIPATION_CONFIRMED");
		assertThat(notificationTitles(host, "PARTICIPATION_CANCELED"))
				.containsExactly(nicknameOf(missing) + "님의 입금이 확인되지 않아 자리가 비었어요");
		assertThat(notificationTypes(host)).doesNotContain("MATCH_CANCELED");
	}

	@Test
	void cancelingAReportReopensTheSeatAndTellsTheHost() throws Exception {
		Match match = recruitingMatch(1, 1);
		User waiting = activeUser(Gender.FEMALE);
		long waitingId = paymentInfoSubmitted(waiting, match);
		User leaving = activeUser(Gender.FEMALE);
		long leavingId = reportedApplication(leaving, match);

		cancel(leaving, leavingId).andExpect(status().isOk());

		assertThat(notificationTitles(host, "PARTICIPATION_CANCELED"))
				.containsExactly(nicknameOf(leaving) + "님이 참가를 취소했어요");
		reportPayment(waiting, waitingId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("PAYMENT_REPORTED"));
		assertThat(matchStatus(match)).isEqualTo("RECRUITING");
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void confirmedMatchRecruitsAgainWhenEveryoneLeavesBeforeTheRecruitmentDeadline(boolean paid) throws Exception {
		Match match = recruitingMatch(1, 2);
		User canceling = activeUser(Gender.FEMALE);
		long cancelingId = paid ? confirmedApplication(canceling, match) : reportedApplication(canceling, match);
		long rejectedId = reportedApplication(activeUser(Gender.FEMALE), match);
		confirmWithCurrentPlayers(match);

		rejectReport(rejectedId).andExpect(status().isOk());
		assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
		cancel(canceling, cancelingId).andExpect(status().isOk());

		assertThat(jdbcTemplate.queryForMap("SELECT status, confirmed_at, confirmation_type FROM match WHERE id = ?",
				match.getId()))
				.containsEntry("status", "RECRUITING").containsEntry("confirmed_at", null)
				.containsEntry("confirmation_type", null);
		assertThat(notificationTitles(host, "PARTICIPATION_CANCELED")).hasSize(2);
		assertThat(notificationTypes(host)).doesNotContain("MATCH_CANCELED");
		apply(activeUser(Gender.FEMALE), match);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void confirmedMatchIsCanceledWhenEveryoneLeavesAfterTheRecruitmentDeadline(boolean rejectedLast) throws Exception {
		Match match = recruitingMatch(1, 2);
		User canceling = activeUser(Gender.FEMALE);
		long cancelingId = reportedApplication(canceling, match);
		long rejectedId = reportedApplication(activeUser(Gender.FEMALE), match);
		confirmWithCurrentPlayers(match);
		startsAt(match, clock.instant().plus(1, ChronoUnit.HOURS));

		if (rejectedLast) {
			cancel(canceling, cancelingId).andExpect(status().isOk());
			assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
			rejectReport(rejectedId).andExpect(status().isOk());
		} else {
			rejectReport(rejectedId).andExpect(status().isOk());
			assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
			cancel(canceling, cancelingId).andExpect(status().isOk());
		}

		assertThat(jdbcTemplate.queryForMap("SELECT status, cancel_reason FROM match WHERE id = ?", match.getId()))
				.containsEntry("status", "CANCELED").containsEntry("cancel_reason", "NOT_ENOUGH_PLAYERS");
		assertThat(notificationTitles(host, "PARTICIPATION_CANCELED")).hasSize(2);
		assertThat(notificationTitles(host, "MATCH_CANCELED")).containsExactly("남은 참가자가 없어 매치가 취소됐어요");
	}

	@Test
	void reportWaitingOnConfirmOfTheLastSeatSeesExpiredApplication() throws Exception {
		Match match = recruitingMatch(1, 1);
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = paymentInfoSubmitted(applicant, match);
		long confirmingId = reportedApplication(activeUser(Gender.FEMALE), match);
		CountDownLatch confirmed = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchPaymentService.confirm(admin.getId(), "127.0.0.1", confirmingId);
					confirmed.countDown();
					await(release);
				}));
		assertThat(confirmed.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> reporting = executor.submit(
				() -> catchThrowable(() -> matchPaymentService.report(applicant.getId(), applicationId)));
		awaitBlockedOnLock();
		assertThat(reporting).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(reporting.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchApplicationErrorStatus.PAYMENT_NOT_PENDING));
		assertThat(applicationRow(applicationId)).containsEntry("status", "EXPIRED")
				.containsEntry("payment_reported_at", null);
	}

	@Test
	void confirmWaitingOnApplyExpiresTheNewApplicationOfTheFilledGender() throws Exception {
		Match match = recruitingMatch(1, 1);
		long confirmingId = acceptedApplication(activeUser(Gender.FEMALE), match);
		User lateApplicant = activeUser(Gender.FEMALE);
		List<Long> applied = new ArrayList<>();
		CountDownLatch appliedLatch = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					applied.add(apply(lateApplicant, match));
					appliedLatch.countDown();
					await(release);
				}));
		assertThat(appliedLatch.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> confirming = executor.submit(
				() -> catchThrowable(() -> matchPaymentService.confirm(admin.getId(), "127.0.0.1", confirmingId)));
		awaitBlockedOnLock();
		assertThat(confirming).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(confirming.get(30, TimeUnit.SECONDS)).isNull();
		assertThat(applicationStatus(confirmingId)).isEqualTo("CONFIRMED");
		assertThat(applicationStatus(applied.getFirst())).isEqualTo("EXPIRED");
	}

	@Test
	void confirmWaitingOnApplicantCancelSeesCanceledApplication() throws Exception {
		Match match = recruitingMatch(1, 2);
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = reportedApplication(applicant, match);
		CountDownLatch canceled = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchApplicationService.cancel(applicant.getId(), applicationId, null);
					canceled.countDown();
					await(release);
				}));
		assertThat(canceled.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> confirming = executor.submit(
				() -> catchThrowable(() -> matchPaymentService.confirm(admin.getId(), "127.0.0.1", applicationId)));
		awaitBlockedOnLock();
		assertThat(confirming).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(confirming.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchApplicationErrorStatus.PAYMENT_NOT_AWAITING));
		assertThat(applicationRow(applicationId)).containsEntry("status", "CANCELED")
				.containsEntry("payment_confirmed_at", null);
	}

	@Test
	void confirmWaitingOnMatchCancelSeesCanceledApplication() throws Exception {
		Match match = recruitingMatch(1, 2);
		long applicationId = reportedApplication(activeUser(Gender.FEMALE), match);
		CountDownLatch canceled = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchCancellationService.cancelByHost(host.getId(), match.getId(),
							new MatchCancelRequest(MatchCancelReason.WEATHER, null));
					canceled.countDown();
					await(release);
				}));
		assertThat(canceled.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> confirming = executor.submit(
				() -> catchThrowable(() -> matchPaymentService.confirm(admin.getId(), "127.0.0.1", applicationId)));
		awaitBlockedOnLock();
		assertThat(confirming).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(confirming.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchApplicationErrorStatus.PAYMENT_NOT_AWAITING));
		assertThat(applicationRow(applicationId)).containsEntry("status", "CANCELED")
				.containsEntry("cancel_reason", "MATCH_CANCELED");
		mvc.perform(get("/api/v1/host/matches/{matchId}/applications", match.getId())
						.header("Authorization", bearer(host)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.recruitment.currentParticipantCount").value(2))
				.andExpect(jsonPath("$.result.participants[1].applicationId").value(applicationId));
	}

	private void confirmWithCurrentPlayers(Match match) {
		startsAt(match, clock.instant().plus(20, ChronoUnit.HOURS));
		matchFollowUpService.confirmWithCurrentPlayers(host.getId(), match.getId());
	}

	private void startsAt(Match match, Instant startsAt) {
		jdbcTemplate.update("""
				UPDATE court_slot SET starts_at = ?, ends_at = ?
				WHERE id = (SELECT court_slot_id FROM match WHERE id = ?)
				""", Timestamp.from(startsAt), Timestamp.from(startsAt.plus(2, ChronoUnit.HOURS)), match.getId());
		jdbcTemplate.update("UPDATE match SET recruitment_deadline = ? WHERE id = ?",
				Timestamp.from(startsAt.minus(2, ChronoUnit.HOURS)), match.getId());
	}

	private long apply(User applicant, Match match) {
		return matchApplicationService.apply(applicant.getId(), match.getId()).applicationId();
	}

	private long acceptedApplication(User applicant, Match match) {
		long applicationId = apply(applicant, match);
		matchApplicationService.accept(host.getId(), match.getId(), applicationId);
		return applicationId;
	}

	private long paymentInfoSubmitted(User applicant, Match match) {
		long applicationId = acceptedApplication(applicant, match);
		matchPaymentService.submitPaymentInfo(applicant.getId(), applicationId,
				new MatchApplicationPaymentInfoRequest("홍길동", "01012345678", true, true, true, true));
		return applicationId;
	}

	private long reportedApplication(User applicant, Match match) {
		long applicationId = paymentInfoSubmitted(applicant, match);
		matchPaymentService.report(applicant.getId(), applicationId);
		return applicationId;
	}

	private long confirmedApplication(User applicant, Match match) {
		long applicationId = acceptedApplication(applicant, match);
		matchPaymentService.confirm(admin.getId(), "127.0.0.1", applicationId);
		return applicationId;
	}

	private ResultActions submitPaymentInfo(User user, long applicationId, String body) throws Exception {
		return mvc.perform(post("/api/v1/applications/{id}/payment-info", applicationId)
				.header("Authorization", bearer(user)).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions changeDepositorName(User user, long applicationId, String depositorName) throws Exception {
		return mvc.perform(put("/api/v1/applications/{id}/depositor-name", applicationId)
				.header("Authorization", bearer(user)).contentType(MediaType.APPLICATION_JSON)
				.content("{\"depositorName\":\"" + depositorName + "\"}"));
	}

	private ResultActions reportPayment(User user, long applicationId) throws Exception {
		return mvc.perform(post("/api/v1/applications/{id}/report-payment", applicationId)
				.header("Authorization", bearer(user)));
	}

	private ResultActions cancel(User user, long applicationId) throws Exception {
		return mvc.perform(post("/api/v1/applications/{id}/cancel", applicationId)
				.header("Authorization", bearer(user)));
	}

	private ResultActions detail(User user, Match match) throws Exception {
		return mvc.perform(get("/api/v1/matches/{matchId}", match.getId()).header("Authorization", bearer(user)));
	}

	private Instant closedAt(long applicationId) {
		return ((Timestamp) applicationRow(applicationId).get("closed_at")).toInstant();
	}

	private ResultActions applicationDetail(User user, long applicationId) throws Exception {
		return mvc.perform(get("/api/v1/applications/{applicationId}", applicationId)
				.header("Authorization", bearer(user))).andExpect(status().isOk());
	}

	private ResultActions confirmPayment(long applicationId) throws Exception {
		return admin(post("/api/v1/admin/payments/{id}/confirm", applicationId).header("Origin", ADMIN_ORIGIN));
	}

	private ResultActions rejectReport(long applicationId) throws Exception {
		return admin(post("/api/v1/admin/payments/{id}/reject", applicationId).header("Origin", ADMIN_ORIGIN));
	}

	private ResultActions admin(MockHttpServletRequestBuilder request) throws Exception {
		return mvc.perform(request.header("Authorization",
				"Bearer " + sessions.login(admin.getId(), LoginTarget.ADMIN).accessToken()));
	}

	private String bearer(User user) {
		return "Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken();
	}

	private User activeUser(Gender gender) {
		User saved = userRepository.save(EntityFixtures.user(entityManager, nickname(), gender));
		userIds.add(saved.getId());
		return saved;
	}

	private Match recruitingMatch(int maleRecruitCount, int femaleRecruitCount) {
		if (host == null) {
			host = activeUser(Gender.MALE);
			admin = activeUser(Gender.MALE);
			jdbcTemplate.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin.getId());
		}
		Instant startsAt = clock.instant().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
		Court court = courtRepository.save(EntityFixtures.court());
		courtIds.add(court.getId());
		CourtSlot courtSlot = courtSlotRepository.save(EntityFixtures.courtSlot(court, host, "1", startsAt));
		Match match = matchRepository.save(Match.builder()
				.courtSlot(courtSlot)
				.host(host)
				.matchTypes(Set.of(MatchType.MIXED_DOUBLES))
				.maleRecruitCount(maleRecruitCount)
				.femaleRecruitCount(femaleRecruitCount)
				.minNtrp(new BigDecimal("2.5"))
				.maxNtrp(new BigDecimal("3.5"))
				.participationFee(3500)
				.recruitmentDeadline(clock.instant().plus(1, ChronoUnit.DAYS))
				.preferredAgeGroups(Set.of(AgeGroup.TWENTIES))
				.build());
		matchIds.add(match.getId());
		jdbcTemplate.update("UPDATE match SET status = 'RECRUITING' WHERE id = ?", match.getId());
		return match;
	}

	private Map<String, Object> applicationRow(long applicationId) {
		return jdbcTemplate.queryForMap("SELECT * FROM match_application WHERE id = ?", applicationId);
	}

	private String applicationStatus(long applicationId) {
		return jdbcTemplate.queryForObject("SELECT status FROM match_application WHERE id = ?", String.class,
				applicationId);
	}

	private String matchStatus(Match match) {
		return jdbcTemplate.queryForObject("SELECT status FROM match WHERE id = ?", String.class, match.getId());
	}

	private List<String> notificationTypes(User recipient) {
		return jdbcTemplate.queryForList("SELECT type FROM notification WHERE recipient_user_id = ? ORDER BY id",
				String.class, recipient.getId());
	}

	private List<String> notificationTitles(User recipient, String type) {
		return jdbcTemplate.queryForList(
				"SELECT title FROM notification WHERE recipient_user_id = ? AND type = ? ORDER BY id", String.class,
				recipient.getId(), type);
	}

	private String nicknameOf(User user) {
		return jdbcTemplate.queryForObject("SELECT nickname FROM users WHERE id = ?", String.class, user.getId());
	}

	private static void await(CountDownLatch latch) {
		try {
			latch.await(30, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private void awaitBlockedOnLock() throws Exception {
		try (Connection connection = DriverManager.getConnection(dataSource.getJdbcUrl(), dataSource.getUsername(),
				dataSource.getPassword())) {
			long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
			while (System.nanoTime() < deadline) {
				try (ResultSet result = connection.createStatement()
						.executeQuery("SELECT count(*) FROM pg_locks WHERE NOT granted")) {
					result.next();
					if (result.getInt(1) > 0) {
						return;
					}
				}
				Thread.sleep(20);
			}
		}
		throw new AssertionError("Second transaction did not wait on the row lock held by the first transaction");
	}

	private static String nickname() {
		return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 11);
	}
}
