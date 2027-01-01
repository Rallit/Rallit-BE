package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import java.time.YearMonth;
import java.time.ZoneId;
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

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.court.repository.CourtSlotRepository;
import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchCancelReason;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.exception.MatchApplicationErrorStatus;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.service.MatchApplicationExpiry;
import com.rallit.domain.match.service.MatchApplicationService;
import com.rallit.domain.match.service.MatchCancellationService;
import com.rallit.domain.match.service.MatchFinalDeadlineFollowUp;
import com.rallit.domain.match.service.MatchFollowUpService;
import com.rallit.domain.match.service.MatchPaymentService;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
class HostMatchApplicationIntegrationTest extends IntegrationTestSupport {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private static final String NOT_ENOUGH_PLAYERS = "{\"reason\":\"NOT_ENOUGH_PLAYERS\"}";

	private static final MatchCancelRequest NOT_ENOUGH_PLAYERS_REQUEST =
			new MatchCancelRequest(MatchCancelReason.NOT_ENOUGH_PLAYERS, null);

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
	private MatchApplicationExpiry matchApplicationExpiry;

	@Autowired
	private MatchCancellationService matchCancellationService;

	@Autowired
	private MatchFollowUpService matchFollowUpService;

	@Autowired
	private MatchFinalDeadlineFollowUp finalDeadlineFollowUp;

	@Autowired
	private MatchPaymentService matchPaymentService;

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

	@AfterEach
	void tearDown() {
		executor.shutdownNow();
		matchIds.forEach(id -> jdbcTemplate.update("DELETE FROM notification WHERE match_id = ?", id));
		matchIds.forEach(id -> jdbcTemplate.update("DELETE FROM match_application WHERE match_id = ?", id));
		matchIds.forEach(id -> jdbcTemplate.update("DELETE FROM match WHERE id = ?", id));
		courtIds.forEach(id -> jdbcTemplate.update("DELETE FROM court_slot WHERE court_id = ?", id));
		courtIds.forEach(id -> jdbcTemplate.update("DELETE FROM court WHERE id = ?", id));
		userIds.forEach(id -> jdbcTemplate.update("DELETE FROM users WHERE id = ?", id));
	}

	@Test
	void hostSeesPendingApplicantsAndAcceptedParticipantsIncludingHost() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		User accepted = activeUser(Gender.FEMALE);
		long acceptedId = apply(accepted, match);
		long confirmedId = apply(activeUser(Gender.FEMALE), match);
		User pendingMale = activeUser(Gender.MALE);
		long pendingMaleId = apply(pendingMale, match);
		long pendingFemaleId = apply(activeUser(Gender.FEMALE), match);
		long canceledId = apply(activeUser(Gender.FEMALE), match);
		long rejectedId = apply(activeUser(Gender.MALE), match);
		accept(host, match, acceptedId).andExpect(status().isOk());
		jdbcTemplate.update("UPDATE match_application SET status = 'CONFIRMED', accepted_at = now(), "
				+ "payment_confirmed_at = now() WHERE id = ?", confirmedId);
		matchApplicationService.cancel(userIdOf(canceledId), canceledId, null);
		reject(host, match, rejectedId).andExpect(status().isOk());

		hostApplications(host, match)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.match.matchId").value(match.getId()))
				.andExpect(jsonPath("$.result.match.status").value("RECRUITING"))
				.andExpect(jsonPath("$.result.match.matchTypes[0]").value("MIXED_DOUBLES"))
				.andExpect(jsonPath("$.result.match.courtName").value("장충테니스장"))
				.andExpect(jsonPath("$.result.match.courtNumber").value("1"))
				.andExpect(jsonPath("$.result.match.courtSlotStatus").doesNotExist())
				.andExpect(jsonPath("$.result.match.startsAt").value(match.getCourtSlot().getStartsAt().toString()))
				.andExpect(jsonPath("$.result.recruitment.capacity").value(4))
				.andExpect(jsonPath("$.result.recruitment.currentParticipantCount").value(2))
				.andExpect(jsonPath("$.result.recruitment.pendingCount").value(2))
				.andExpect(jsonPath("$.result.recruitment.male.recruitCount").value(1))
				.andExpect(jsonPath("$.result.recruitment.male.occupiedCount").value(0))
				.andExpect(jsonPath("$.result.recruitment.male.remainingCount").value(1))
				.andExpect(jsonPath("$.result.recruitment.female.recruitCount").value(2))
				.andExpect(jsonPath("$.result.recruitment.female.occupiedCount").value(1))
				.andExpect(jsonPath("$.result.recruitment.female.remainingCount").value(1))
				.andExpect(jsonPath("$.result.recruitment.recruitmentFilled").value(false))
				.andExpect(jsonPath("$.result.pendingApplications.length()").value(2))
				.andExpect(jsonPath("$.result.pendingApplications[0].applicationId").value(pendingMaleId))
				.andExpect(jsonPath("$.result.pendingApplications[0].appliedAt").value(org.hamcrest.Matchers.endsWith("Z")))
				.andExpect(jsonPath("$.result.pendingApplications[0].applicant.userId").value(pendingMale.getId()))
				.andExpect(jsonPath("$.result.pendingApplications[0].applicant.nickname")
						.value(pendingMale.getNickname()))
				.andExpect(jsonPath("$.result.pendingApplications[0].applicant.gender").value("MALE"))
				.andExpect(jsonPath("$.result.pendingApplications[0].applicant.ntrp").value(3.0))
				.andExpect(jsonPath("$.result.pendingApplications[0].applicant.ageGroup").value("TWENTIES"))
				.andExpect(jsonPath("$.result.pendingApplications[0].applicant.experienceYears")
						.value((int) ChronoUnit.YEARS.between(EntityFixtures.TENNIS_STARTED_ON,
								YearMonth.from(clock.instant().atZone(SEOUL)))))
				.andExpect(jsonPath("$.result.pendingApplications[1].applicationId").value(pendingFemaleId))
				.andExpect(jsonPath("$.result.participants.length()").value(3))
				.andExpect(jsonPath("$.result.participants[0].host").value(true))
				.andExpect(jsonPath("$.result.participants[0].user.userId").value(host.getId()))
				.andExpect(jsonPath("$.result.participants[0].applicationId").doesNotExist())
				.andExpect(jsonPath("$.result.participants[1].host").value(false))
				.andExpect(jsonPath("$.result.participants[1].applicationId").value(acceptedId))
				.andExpect(jsonPath("$.result.participants[1].status").value("PAYMENT_PENDING"))
				.andExpect(jsonPath("$.result.participants[1].paymentDueAt").isNotEmpty())
				.andExpect(jsonPath("$.result.participants[1].user.userId").value(accepted.getId()))
				.andExpect(jsonPath("$.result.participants[2].applicationId").value(confirmedId))
				.andExpect(jsonPath("$.result.participants[2].status").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.participants[2].paymentDueAt").doesNotExist());
	}

	@Test
	void onlyHostCanViewApplicationManagement() throws Exception {
		Match match = recruitingMatch(activeUser(Gender.MALE), 1, 2);
		apply(activeUser(Gender.FEMALE), match);

		hostApplications(activeUser(Gender.FEMALE), match)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("NOT_MATCH_HOST"));
		mvc.perform(get("/api/v1/host/matches/{matchId}/applications", Long.MAX_VALUE)
						.header("Authorization", bearer(activeUser(Gender.MALE))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));
		mvc.perform(get("/api/v1/host/matches/{matchId}/applications", match.getId()))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void acceptWaitsForPaymentForTwentyFourHoursWithPaymentCode() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		Instant before = clock.instant().truncatedTo(ChronoUnit.MICROS);

		String body = accept(host, match, applicationId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.applicationId").value(applicationId))
				.andExpect(jsonPath("$.result.status").value("PAYMENT_PENDING"))
				.andReturn().getResponse().getContentAsString();

		Map<String, Object> row = applicationRow(applicationId);
		Instant acceptedAt = ((Timestamp) row.get("accepted_at")).toInstant();
		assertThat(row.get("status")).isEqualTo("PAYMENT_PENDING");
		assertThat(acceptedAt).isAfterOrEqualTo(before).isBeforeOrEqualTo(clock.instant());
		assertThat(((Timestamp) row.get("payment_due_at")).toInstant()).isEqualTo(acceptedAt.plus(1, ChronoUnit.DAYS));
		assertThat(row.get("depositor_name")).isNull();
		assertThat(row.get("payment_confirmed_at")).isNull();
		assertThat(Instant.parse(JsonPath.read(body, "$.result.acceptedAt"))).isEqualTo(acceptedAt);
		assertThat(Instant.parse(JsonPath.read(body, "$.result.paymentDueAt")))
				.isEqualTo(acceptedAt.plus(1, ChronoUnit.DAYS));
		assertThat(occupiedSeats(match)).isZero();
		assertThat(matchStatus(match)).isEqualTo("RECRUITING");
	}

	@Test
	void paymentDueIsCappedAtTwoHoursBeforeMatchStart() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 2);
		long applicationId = apply(activeUser(Gender.FEMALE), match);

		accept(host, match, applicationId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.paymentDueAt")
						.value(match.getCourtSlot().getStartsAt().minus(2, ChronoUnit.HOURS).toString()));
	}

	@Test
	void onlyConfirmedApplicationsOccupySeats() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 2, 1);
		long firstFemaleId = apply(activeUser(Gender.FEMALE), match);
		long secondFemaleId = apply(activeUser(Gender.FEMALE), match);
		long confirmedMaleId = apply(activeUser(Gender.MALE), match);
		long secondMaleId = apply(activeUser(Gender.MALE), match);
		long thirdMaleId = apply(activeUser(Gender.MALE), match);
		jdbcTemplate.update("UPDATE match_application SET status = 'CONFIRMED' WHERE id = ?", confirmedMaleId);

		accept(host, match, firstFemaleId).andExpect(status().isOk());
		accept(host, match, secondMaleId).andExpect(status().isOk());
		accept(host, match, thirdMaleId).andExpect(status().isOk());

		assertThat(applicationStatus(thirdMaleId)).isEqualTo("PAYMENT_PENDING");
		hostApplications(host, match)
				.andExpect(jsonPath("$.result.recruitment.capacity").value(4))
				.andExpect(jsonPath("$.result.recruitment.currentParticipantCount").value(2))
				.andExpect(jsonPath("$.result.recruitment.female.remainingCount").value(1))
				.andExpect(jsonPath("$.result.recruitment.recruitmentFilled").value(false))
				.andExpect(jsonPath("$.result.participants.length()").value(5));
		jdbcTemplate.update("UPDATE match_application SET status = 'CONFIRMED' WHERE id = ?", firstFemaleId);
		accept(host, match, secondFemaleId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SEAT_UNAVAILABLE"));
		assertThat(applicationStatus(secondFemaleId)).isEqualTo("PENDING");
	}

	@Test
	void rejectedApplicationOccupiesNoSeat() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 1);
		User rejected = activeUser(Gender.FEMALE);
		long rejectedId = apply(rejected, match);
		long acceptedId = apply(activeUser(Gender.FEMALE), match);

		reject(host, match, rejectedId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.applicationId").value(rejectedId))
				.andExpect(jsonPath("$.result.status").value("REJECTED"))
				.andExpect(jsonPath("$.result.rejectReason").doesNotExist());
		accept(host, match, acceptedId).andExpect(status().isOk());

		Map<String, Object> row = applicationRow(rejectedId);
		assertThat(row.get("status")).isEqualTo("REJECTED");
		assertThat(row).doesNotContainKey("reject_reason");
		assertThat(row.get("accepted_at")).isNull();
		assertThat(row.get("payment_due_at")).isNull();
		mvc.perform(get("/api/v1/applications/{id}", rejectedId).header("Authorization", bearer(rejected)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("REJECTED"))
				.andExpect(jsonPath("$.result.rejectReason").doesNotExist());
	}

	@Test
	void rejectIgnoresReasonSentByOlderClients() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long knownReasonId = apply(activeUser(Gender.FEMALE), match);
		long unknownReasonId = apply(activeUser(Gender.FEMALE), match);

		for (var request : List.of(Map.entry(knownReasonId, "{\"reason\":\"SKILL_GAP\"}"),
				Map.entry(unknownReasonId, "{\"reason\":\"실력 차이\"}"))) {
			mvc.perform(post("/api/v1/host/matches/{matchId}/applications/{id}/reject", match.getId(), request.getKey())
							.header("Authorization", bearer(host))
							.contentType(MediaType.APPLICATION_JSON)
							.content(request.getValue()))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.result.status").value("REJECTED"))
					.andExpect(jsonPath("$.result.rejectReason").doesNotExist());
			assertThat(applicationStatus(request.getKey())).isEqualTo("REJECTED");
		}
	}

	@Test
	void blocksNonHostAndApplicationOfAnotherMatch() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = apply(applicant, match);
		User otherHost = activeUser(Gender.MALE);
		Match otherMatch = recruitingMatch(otherHost, 1, 2);

		for (User user : List.of(applicant, otherHost)) {
			accept(user, match, applicationId)
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("NOT_MATCH_HOST"));
			reject(user, match, applicationId)
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("NOT_MATCH_HOST"));
		}
		accept(otherHost, otherMatch, applicationId)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("APPLICATION_NOT_FOUND"));
		reject(otherHost, otherMatch, applicationId)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("APPLICATION_NOT_FOUND"));
		mvc.perform(post("/api/v1/host/matches/{matchId}/applications/{id}/accept", match.getId(), applicationId))
				.andExpect(status().isUnauthorized());

		assertThat(applicationStatus(applicationId)).isEqualTo("PENDING");
	}

	@Test
	void processedApplicationCannotBeAcceptedOrRejectedAgain() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long acceptedId = apply(activeUser(Gender.FEMALE), match);
		long rejectedId = apply(activeUser(Gender.FEMALE), match);
		accept(host, match, acceptedId).andExpect(status().isOk());
		reject(host, match, rejectedId).andExpect(status().isOk());
		Map<String, Object> acceptedRow = applicationRow(acceptedId);

		accept(host, match, acceptedId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("APPLICATION_NOT_PENDING"));
		reject(host, match, acceptedId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("APPLICATION_NOT_PENDING"));
		accept(host, match, rejectedId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("APPLICATION_NOT_PENDING"));
		reject(host, match, rejectedId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("APPLICATION_NOT_PENDING"));
		for (String status : List.of("CONFIRMED", "CANCELED", "EXPIRED")) {
			jdbcTemplate.update("UPDATE match_application SET status = ?, "
					+ "closed_at = CASE WHEN ? IN ('REJECTED', 'CANCELED', 'EXPIRED') THEN now() END WHERE id = ?",
					status, status, rejectedId);
			accept(host, match, rejectedId)
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("APPLICATION_NOT_PENDING"));
			assertThat(applicationStatus(rejectedId)).isEqualTo(status);
		}

		assertThat(applicationRow(acceptedId)).isEqualTo(acceptedRow);
		assertThat(occupiedSeats(match)).isZero();
	}

	@Test
	void cancelRejectionReturnsApplicationToPendingSoHostCanAcceptIt() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = apply(applicant, match);
		reject(host, match, applicationId).andExpect(status().isOk());

		cancelRejection(host, match, applicationId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.applicationId").value(applicationId))
				.andExpect(jsonPath("$.result.status").value("PENDING"));

		Map<String, Object> row = applicationRow(applicationId);
		assertThat(row.get("status")).isEqualTo("PENDING");
		assertThat(row.get("closed_at")).isNull();
		hostApplications(host, match)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.pendingApplications.length()").value(1))
				.andExpect(jsonPath("$.result.pendingApplications[0].applicationId").value(applicationId));
		mvc.perform(get("/api/v1/applications/{id}", applicationId).header("Authorization", bearer(applicant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("PENDING"));
		accept(host, match, applicationId).andExpect(status().isOk());
		assertThat(applicationStatus(applicationId)).isEqualTo("PAYMENT_PENDING");
	}

	@Test
	void onlyHostCanCancelRejectionOfRejectedApplication() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		User applicant = activeUser(Gender.FEMALE);
		long rejectedId = apply(applicant, match);
		reject(host, match, rejectedId).andExpect(status().isOk());
		long pendingId = apply(activeUser(Gender.FEMALE), match);
		long acceptedId = apply(activeUser(Gender.MALE), match);
		accept(host, match, acceptedId).andExpect(status().isOk());
		User otherHost = activeUser(Gender.MALE);
		Match otherMatch = recruitingMatch(otherHost, 1, 2);

		for (User user : List.of(applicant, otherHost)) {
			cancelRejection(user, match, rejectedId)
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("NOT_MATCH_HOST"));
		}
		cancelRejection(otherHost, otherMatch, rejectedId)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("APPLICATION_NOT_FOUND"));
		mvc.perform(post("/api/v1/host/matches/{matchId}/applications/{id}/cancel-rejection", Long.MAX_VALUE,
						rejectedId).header("Authorization", bearer(host)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));
		mvc.perform(post("/api/v1/host/matches/{matchId}/applications/{id}/cancel-rejection", match.getId(),
						rejectedId))
				.andExpect(status().isUnauthorized());
		for (long applicationId : List.of(pendingId, acceptedId)) {
			cancelRejection(host, match, applicationId)
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("APPLICATION_NOT_REJECTED"));
		}
		for (String status : List.of("CANCELED", "EXPIRED")) {
			jdbcTemplate.update("UPDATE match_application SET status = ?, closed_at = now() WHERE id = ?", status,
					pendingId);
			cancelRejection(host, match, pendingId)
					.andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("APPLICATION_NOT_REJECTED"));
			assertThat(applicationStatus(pendingId)).isEqualTo(status);
		}

		assertThat(applicationStatus(rejectedId)).isEqualTo("REJECTED");
		assertThat(applicationStatus(acceptedId)).isEqualTo("PAYMENT_PENDING");
	}

	@Test
	void cancelRejectionIsRefusedWhenTheGenderIsAlreadyFull() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 1);
		long rejectedId = apply(activeUser(Gender.FEMALE), match);
		long confirmedId = apply(activeUser(Gender.FEMALE), match);
		reject(host, match, rejectedId).andExpect(status().isOk());
		confirmParticipant(host, match, confirmedId);
		Map<String, Object> rejectedRow = applicationRow(rejectedId);

		cancelRejection(host, match, rejectedId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SEAT_UNAVAILABLE"));

		assertThat(applicationRow(rejectedId)).isEqualTo(rejectedRow);
	}

	@Test
	void acceptDueIsADayAfterApplyingOrTwoHoursBeforeTheStartWhicheverComesFirst() {
		User host = activeUser(Gender.MALE);
		Match later = recruitingMatch(host, 1, 2);
		Match soon = underCapacityMatch(host, 1, 2);
		Instant before = clock.instant().truncatedTo(ChronoUnit.MICROS);
		long laterId = apply(activeUser(Gender.FEMALE), later);
		long soonId = apply(activeUser(Gender.FEMALE), soon);
		Instant after = clock.instant();

		assertThat(((Timestamp) applicationRow(laterId).get("accept_due_at")).toInstant())
				.isBetween(before.plus(1, ChronoUnit.DAYS), after.plus(1, ChronoUnit.DAYS));
		assertThat(((Timestamp) applicationRow(soonId).get("accept_due_at")).toInstant())
				.isEqualTo(soon.getCourtSlot().getStartsAt().minus(2, ChronoUnit.HOURS));
	}

	@Test
	void hostCannotAnswerOrRestoreAnApplicationAfterTheAcceptDue() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long pendingId = apply(activeUser(Gender.FEMALE), match);
		long rejectedId = apply(activeUser(Gender.FEMALE), match);
		reject(host, match, rejectedId).andExpect(status().isOk());
		jdbcTemplate.update("UPDATE match_application SET accept_due_at = ? WHERE id IN (?, ?)",
				Timestamp.from(clock.instant()), pendingId, rejectedId);

		accept(host, match, pendingId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ACCEPT_DUE_PASSED"));
		reject(host, match, pendingId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ACCEPT_DUE_PASSED"));
		cancelRejection(host, match, rejectedId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ACCEPT_DUE_PASSED"));

		assertThat(applicationStatus(pendingId)).isEqualTo("PENDING");
		assertThat(applicationStatus(rejectedId)).isEqualTo("REJECTED");
	}

	@Test
	void expiryWaitingOnAnAcceptJustBeforeTheDueSeesTheAcceptedApplication() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		Instant dueAt = clock.instant().plus(2, ChronoUnit.SECONDS);
		jdbcTemplate.update("UPDATE match_application SET accept_due_at = ? WHERE id = ?", Timestamp.from(dueAt),
				applicationId);
		CountDownLatch accepted = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchApplicationService.accept(host.getId(), match.getId(), applicationId);
					accepted.countDown();
					await(release);
				}));
		assertThat(accepted.await(30, TimeUnit.SECONDS)).isTrue();
		Thread.sleep(Math.max(0, Duration.between(clock.instant(), dueAt).toMillis()) + 50);
		Future<?> expiring = executor.submit(() -> matchApplicationExpiry.expire(match.getId()));
		awaitBlockedOnLock();
		assertThat(expiring).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);
		expiring.get(30, TimeUnit.SECONDS);

		assertThat(applicationStatus(applicationId)).isEqualTo("PAYMENT_PENDING");
	}

	@Test
	void acceptWaitingOnExpirySeesTheExpiredApplication() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		jdbcTemplate.update("UPDATE match_application SET accept_due_at = ? WHERE id = ?",
				Timestamp.from(clock.instant()), applicationId);
		CountDownLatch expired = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchApplicationExpiry.expire(match.getId());
					expired.countDown();
					await(release);
				}));
		assertThat(expired.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> accepting = executor.submit(
				() -> catchThrowable(() -> matchApplicationService.accept(host.getId(), match.getId(), applicationId)));
		awaitBlockedOnLock();
		assertThat(accepting).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(accepting.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchApplicationErrorStatus.APPLICATION_NOT_PENDING));
		assertThat(applicationStatus(applicationId)).isEqualTo("EXPIRED");
	}

	@Test
	void cancelRejectionRequiresRecruitingMatchBeforeDeadline() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		reject(host, match, applicationId).andExpect(status().isOk());
		Map<String, Object> rejectedRow = applicationRow(applicationId);
		jdbcTemplate.update("UPDATE match SET recruitment_deadline = ? WHERE id = ?",
				Timestamp.from(clock.instant().minus(1, ChronoUnit.MINUTES)), match.getId());

		cancelRejection(host, match, applicationId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_RECRUITMENT_CLOSED"));
		jdbcTemplate.update("UPDATE match SET status = 'CANCELED' WHERE id = ?", match.getId());
		cancelRejection(host, match, applicationId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_RECRUITING"));

		assertThat(applicationRow(applicationId)).isEqualTo(rejectedRow);
	}

	@Test
	void acceptRequiresRecruitingMatchBeforeDeadline() throws Exception {
		User host = activeUser(Gender.MALE);
		Match canceled = match(host, 1, 2, clock.instant().plus(1, ChronoUnit.DAYS),
				clock.instant().plus(3, ChronoUnit.DAYS));
		jdbcTemplate.update("UPDATE match SET status = 'CANCELED' WHERE id = ?", canceled.getId());
		Match closed = recruitingMatch(host, 1, 2);
		long canceledApplicationId = insertPendingApplication(canceled, activeUser(Gender.FEMALE));
		long closedApplicationId = apply(activeUser(Gender.FEMALE), closed);
		jdbcTemplate.update("UPDATE match SET recruitment_deadline = ? WHERE id = ?",
				Timestamp.from(clock.instant().minus(1, ChronoUnit.MINUTES)), closed.getId());

		accept(host, canceled, canceledApplicationId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_RECRUITING"));
		accept(host, closed, closedApplicationId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_RECRUITMENT_CLOSED"));
		mvc.perform(post("/api/v1/host/matches/{matchId}/applications/{id}/accept", Long.MAX_VALUE, closedApplicationId)
						.header("Authorization", bearer(host)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));

		assertThat(applicationStatus(canceledApplicationId)).isEqualTo("PENDING");
		assertThat(applicationStatus(closedApplicationId)).isEqualTo("PENDING");
	}

	@Test
	void acceptIsBlockedAfterFinalDeadlineTwoHoursBeforeMatchStart() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		Instant startsAt = clock.instant().plus(119, ChronoUnit.MINUTES);
		jdbcTemplate.update("""
				UPDATE court_slot SET starts_at = ?, ends_at = ?
				WHERE id = (SELECT court_slot_id FROM match WHERE id = ?)
				""", Timestamp.from(startsAt), Timestamp.from(startsAt.plus(2, ChronoUnit.HOURS)), match.getId());

		accept(host, match, applicationId)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_RECRUITMENT_CLOSED"));

		assertThat(applicationStatus(applicationId)).isEqualTo("PENDING");
	}

	@Test
	void applicantCancelOfConfirmedParticipantReturnsSeat() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 1);
		User accepted = activeUser(Gender.FEMALE);
		long acceptedId = apply(accepted, match);
		long waitingId = apply(activeUser(Gender.FEMALE), match);
		confirmParticipant(host, match, acceptedId);

		assertThat(applicationStatus(waitingId)).isEqualTo("EXPIRED");
		assertThat(catchThrowable(() -> apply(activeUser(Gender.FEMALE), match)))
				.isInstanceOfSatisfying(GeneralException.class, exception -> assertThat(exception.getCode())
						.isEqualTo(MatchApplicationErrorStatus.RECRUITMENT_FULL));

		mvc.perform(post("/api/v1/applications/{id}/cancel", acceptedId).header("Authorization", bearer(accepted)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("CANCELED"));

		assertThat(occupiedSeats(match)).isZero();
		confirmParticipant(host, match, apply(activeUser(Gender.FEMALE), match));
		assertThat(occupiedSeats(match)).isEqualTo(1);
	}

	@Test
	void acceptWaitingOnPaymentConfirmOfLastSeatSeesExpiredApplication() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 1);
		long firstId = apply(activeUser(Gender.FEMALE), match);
		long secondId = apply(activeUser(Gender.FEMALE), match);
		accept(host, match, firstId).andExpect(status().isOk());
		CountDownLatch confirmed = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchPaymentService.confirm(host.getId(), "127.0.0.1", firstId);
					confirmed.countDown();
					await(release);
				}));
		assertThat(confirmed.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> second = executor.submit(
				() -> catchThrowable(() -> matchApplicationService.accept(host.getId(), match.getId(), secondId)));
		awaitBlockedOnLock();
		assertThat(second).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(second.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode())
						.isEqualTo(MatchApplicationErrorStatus.APPLICATION_NOT_PENDING));
		assertThat(applicationStatus(firstId)).isEqualTo("CONFIRMED");
		assertThat(applicationStatus(secondId)).isEqualTo("EXPIRED");
		assertThat(occupiedSeats(match)).isEqualTo(1);
	}

	@Test
	void rejectWaitingOnAcceptOfSameApplicationSeesAcceptedState() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		CountDownLatch accepted = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchApplicationService.accept(host.getId(), match.getId(), applicationId);
					accepted.countDown();
					await(release);
				}));
		assertThat(accepted.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> rejecting = executor.submit(() -> catchThrowable(() -> matchApplicationService.reject(
				host.getId(), match.getId(), applicationId)));
		awaitBlockedOnLock();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(rejecting.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode())
						.isEqualTo(MatchApplicationErrorStatus.APPLICATION_NOT_PENDING));
		assertThat(applicationStatus(applicationId)).isEqualTo("PAYMENT_PENDING");
	}

	@Test
	void acceptWaitingOnApplicantCancelSeesCanceledStateAndOccupiesNoSeat() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = apply(applicant, match);
		CountDownLatch canceled = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchApplicationService.cancel(applicant.getId(), applicationId, null);
					canceled.countDown();
					await(release);
				}));
		assertThat(canceled.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> accepting = executor.submit(
				() -> catchThrowable(() -> matchApplicationService.accept(host.getId(), match.getId(), applicationId)));
		awaitBlockedOnLock();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(accepting.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode())
						.isEqualTo(MatchApplicationErrorStatus.APPLICATION_NOT_PENDING));
		assertThat(applicationStatus(applicationId)).isEqualTo("CANCELED");
		assertThat(occupiedSeats(match)).isZero();
	}

	@Test
	void nonHostAcceptIsRejectedWithoutWaitingForMatchLock() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		User stranger = activeUser(Gender.MALE);
		CountDownLatch accepted = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchApplicationService.accept(host.getId(), match.getId(), applicationId);
					accepted.countDown();
					await(release);
				}));
		assertThat(accepted.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> strangerAccept = executor.submit(
				() -> catchThrowable(() -> matchApplicationService.accept(stranger.getId(), match.getId(),
						applicationId)));

		try {
			assertThat(strangerAccept.get(5, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
					exception -> assertThat(exception.getCode()).isEqualTo(MatchApplicationErrorStatus.NOT_MATCH_HOST));
		} finally {
			release.countDown();
			holder.get(30, TimeUnit.SECONDS);
		}
	}

	@Test
	void acceptChecksDeadlineAfterWaitingForApplicationLock() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = apply(applicant, match);
		Instant deadline = clock.instant().plus(2, ChronoUnit.SECONDS);
		jdbcTemplate.update("UPDATE match SET recruitment_deadline = ? WHERE id = ?", Timestamp.from(deadline),
				match.getId());
		CountDownLatch canceled = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchApplicationService.cancel(applicant.getId(), applicationId, null);
					canceled.countDown();
					await(release);
					status.setRollbackOnly();
				}));
		assertThat(canceled.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> accepting = executor.submit(
				() -> catchThrowable(() -> matchApplicationService.accept(host.getId(), match.getId(), applicationId)));
		awaitBlockedOnLock();
		Thread.sleep(Math.max(0, Duration.between(clock.instant(), deadline).toMillis()) + 50);
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(accepting.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchErrorStatus.MATCH_RECRUITMENT_CLOSED));
		assertThat(applicationStatus(applicationId)).isEqualTo("PENDING");
	}

	@Test
	void hostCancelsMatchAndClosesRemainingApplicationsAsMatchCanceled() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		User pendingApplicant = activeUser(Gender.FEMALE);
		long pendingId = apply(pendingApplicant, match);
		User confirmedApplicant = activeUser(Gender.FEMALE);
		long confirmedId = apply(confirmedApplicant, match);
		confirmParticipant(host, match, confirmedId);
		long rejectedId = apply(activeUser(Gender.MALE), match);
		reject(host, match, rejectedId).andExpect(status().isOk());
		User selfCanceledApplicant = activeUser(Gender.MALE);
		long selfCanceledId = apply(selfCanceledApplicant, match);
		matchApplicationService.cancel(selfCanceledApplicant.getId(), selfCanceledId,
				MatchApplicationCancelReason.CHANGE_OF_MIND);
		Instant before = clock.instant().truncatedTo(ChronoUnit.MICROS);

		String body = cancelMatch(host, match, "{\"reason\":\"OTHER\",\"detail\":\"  코트 공사  \"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.matchId").value(match.getId()))
				.andExpect(jsonPath("$.result.status").value("CANCELED"))
				.andExpect(jsonPath("$.result.cancellation.reason").value("OTHER"))
				.andExpect(jsonPath("$.result.cancellation.detail").value("코트 공사"))
				.andReturn().getResponse().getContentAsString();

		Instant canceledAt = Instant.parse(JsonPath.read(body, "$.result.cancellation.canceledAt"));
		assertThat(canceledAt).isAfterOrEqualTo(before).isBeforeOrEqualTo(clock.instant());
		assertThat(matchStatus(match)).isEqualTo("CANCELED");
		for (long applicationId : List.of(pendingId, confirmedId)) {
			Map<String, Object> row = applicationRow(applicationId);
			assertThat(row.get("status")).isEqualTo("CANCELED");
			assertThat(row.get("cancel_reason")).isEqualTo("MATCH_CANCELED");
			assertThat(((Timestamp) row.get("canceled_at")).toInstant()).isEqualTo(canceledAt);
		}
		assertThat(applicationStatus(rejectedId)).isEqualTo("REJECTED");
		assertThat(applicationRow(selfCanceledId).get("cancel_reason")).isEqualTo("CHANGE_OF_MIND");
		assertThat(occupiedSeats(match)).isZero();
		mvc.perform(get("/api/v1/users/me/applications/closed").header("Authorization", bearer(confirmedApplicant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].applicationId").value(confirmedId))
				.andExpect(jsonPath("$.result.items[0].applicationStatus").value("CANCELED"))
				.andExpect(jsonPath("$.result.items[0].cancelReason").value("MATCH_CANCELED"))
				.andExpect(jsonPath("$.result.items[0].matchStatus").value("CANCELED"));
		mvc.perform(get("/api/v1/users/me/applications/closed").header("Authorization", bearer(selfCanceledApplicant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].cancelReason").value("CHANGE_OF_MIND"));
		mvc.perform(get("/api/v1/applications/{id}", pendingId).header("Authorization", bearer(pendingApplicant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.cancellation.reason").value("MATCH_CANCELED"));
		mvc.perform(get("/api/v1/applications/{id}", confirmedId).header("Authorization", bearer(confirmedApplicant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.match.status").value("CANCELED"))
				.andExpect(jsonPath("$.result.match.cancellation.reason").value("OTHER"))
				.andExpect(jsonPath("$.result.match.cancellation.detail").value("코트 공사"));
		hostApplications(host, match)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.match.status").value("CANCELED"))
				.andExpect(jsonPath("$.result.match.cancellation.reason").value("OTHER"))
				.andExpect(jsonPath("$.result.pendingApplications.length()").value(0))
				.andExpect(jsonPath("$.result.participants.length()").value(2))
				.andExpect(jsonPath("$.result.participants[0].host").value(true))
				.andExpect(jsonPath("$.result.participants[1].applicationId").value(confirmedId))
				.andExpect(jsonPath("$.result.participants[1].status").value("CANCELED"))
				.andExpect(jsonPath("$.result.recruitment.currentParticipantCount").value(2));
		assertThat(catchThrowable(() -> apply(activeUser(Gender.FEMALE), match)))
				.isInstanceOfSatisfying(GeneralException.class, exception -> assertThat(exception.getCode())
						.isEqualTo(MatchErrorStatus.MATCH_NOT_RECRUITING));
		cancelMatch(host, match)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_CANCELABLE"));
	}

	@Test
	void onlyHostCanCancelMatchBeforeItStarts() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long applicationId = apply(activeUser(Gender.FEMALE), match);

		cancelMatch(activeUser(Gender.FEMALE), match)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_HOST"));
		mvc.perform(post("/api/v1/host/matches/{matchId}/cancel", Long.MAX_VALUE)
						.header("Authorization", bearer(host))
						.contentType(MediaType.APPLICATION_JSON)
						.content(NOT_ENOUGH_PLAYERS))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));
		mvc.perform(post("/api/v1/host/matches/{matchId}/cancel", match.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(NOT_ENOUGH_PLAYERS))
				.andExpect(status().isUnauthorized());
		Instant startsAt = clock.instant().minus(1, ChronoUnit.MINUTES);
		jdbcTemplate.update("""
				UPDATE court_slot SET starts_at = ?, ends_at = ?
				WHERE id = (SELECT court_slot_id FROM match WHERE id = ?)
				""", Timestamp.from(startsAt), Timestamp.from(startsAt.plus(2, ChronoUnit.HOURS)), match.getId());
		cancelMatch(host, match)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_CANCEL_CLOSED"));

		assertThat(matchStatus(match)).isEqualTo("RECRUITING");
		assertThat(applicationStatus(applicationId)).isEqualTo("PENDING");
	}

	@Test
	void cancelRequiresReasonAndDetailOnlyForOther() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);

		cancelMatch(host, match, "{}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
		cancelMatch(host, match, "{\"reason\":\"OTHER\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MATCH_CANCEL_DETAIL_REQUIRED"));
		cancelMatch(host, match, "{\"reason\":\"OTHER\",\"detail\":\"   \"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MATCH_CANCEL_DETAIL_REQUIRED"));
		cancelMatch(host, match, "{\"reason\":\"OTHER\",\"detail\":\"" + "가".repeat(101) + "\"}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
		assertThat(matchStatus(match)).isEqualTo("RECRUITING");

		cancelMatch(host, match, "{\"reason\":\"WEATHER\",\"detail\":\"비 예보\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.cancellation.reason").value("WEATHER"))
				.andExpect(jsonPath("$.result.cancellation.detail").value(nullValue()));
		Map<String, Object> row = jdbcTemplate.queryForMap(
				"SELECT cancel_reason, cancel_reason_detail FROM match WHERE id = ?", match.getId());
		assertThat(row.get("cancel_reason")).isEqualTo("WEATHER");
		assertThat(row.get("cancel_reason_detail")).isNull();
	}

	@Test
	void applicantCannotChooseMatchCanceledAsCancelReason() throws Exception {
		Match match = recruitingMatch(activeUser(Gender.MALE), 1, 2);
		User applicant = activeUser(Gender.FEMALE);
		long applicationId = apply(applicant, match);

		mvc.perform(post("/api/v1/applications/{id}/cancel", applicationId).header("Authorization", bearer(applicant))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"reason\":\"MATCH_CANCELED\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_CANCEL_REASON"));

		assertThat(applicationStatus(applicationId)).isEqualTo("PENDING");
	}

	@Test
	void applyWaitingOnMatchCancelSeesCanceledMatch() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		User applicant = activeUser(Gender.FEMALE);
		CountDownLatch canceled = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchCancellationService.cancelByHost(host.getId(), match.getId(), NOT_ENOUGH_PLAYERS_REQUEST);
					canceled.countDown();
					await(release);
				}));
		assertThat(canceled.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> applying = executor.submit(() -> catchThrowable(() -> apply(applicant, match)));
		awaitBlockedOnLock();
		assertThat(applying).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(applying.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchErrorStatus.MATCH_NOT_RECRUITING));
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM match_application WHERE match_id = ?",
				Integer.class, match.getId())).isZero();
	}

	@Test
	void matchCancelWaitingOnApplyAlsoCancelsTheNewApplication() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		User applicant = activeUser(Gender.FEMALE);
		CountDownLatch applied = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<Long> holder = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
			long applicationId = apply(applicant, match);
			applied.countDown();
			await(release);
			return applicationId;
		}));
		assertThat(applied.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> canceling = executor.submit(
				() -> catchThrowable(() -> matchCancellationService.cancelByHost(host.getId(), match.getId(), NOT_ENOUGH_PLAYERS_REQUEST)));
		awaitBlockedOnLock();
		assertThat(canceling).isNotDone();
		release.countDown();
		long applicationId = holder.get(30, TimeUnit.SECONDS);

		assertThat(canceling.get(30, TimeUnit.SECONDS)).isNull();
		assertThat(matchStatus(match)).isEqualTo("CANCELED");
		assertThat(applicationRow(applicationId).get("cancel_reason")).isEqualTo("MATCH_CANCELED");
	}

	@Test
	void cancelRejectionWaitingOnMatchCancelSeesCanceledMatch() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		reject(host, match, applicationId).andExpect(status().isOk());
		CountDownLatch canceled = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchCancellationService.cancelByHost(host.getId(), match.getId(), NOT_ENOUGH_PLAYERS_REQUEST);
					canceled.countDown();
					await(release);
				}));
		assertThat(canceled.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> undoing = executor.submit(() -> catchThrowable(
				() -> matchApplicationService.cancelRejection(host.getId(), match.getId(), applicationId)));
		awaitBlockedOnLock();
		assertThat(undoing).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(undoing.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchErrorStatus.MATCH_NOT_RECRUITING));
		assertThat(applicationStatus(applicationId)).isEqualTo("REJECTED");
	}

	@Test
	void matchCancelWaitingOnCancelRejectionAlsoCancelsTheRestoredApplication() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		reject(host, match, applicationId).andExpect(status().isOk());
		CountDownLatch restored = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchApplicationService.cancelRejection(host.getId(), match.getId(), applicationId);
					restored.countDown();
					await(release);
				}));
		assertThat(restored.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> canceling = executor.submit(() -> catchThrowable(
				() -> matchCancellationService.cancelByHost(host.getId(), match.getId(), NOT_ENOUGH_PLAYERS_REQUEST)));
		awaitBlockedOnLock();
		assertThat(canceling).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(canceling.get(30, TimeUnit.SECONDS)).isNull();
		assertThat(matchStatus(match)).isEqualTo("CANCELED");
		assertThat(applicationRow(applicationId)).containsEntry("status", "CANCELED")
				.containsEntry("cancel_reason", "MATCH_CANCELED");
	}

	@Test
	void acceptWaitingOnMatchCancelSeesCanceledApplication() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = recruitingMatch(host, 1, 2);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		CountDownLatch canceled = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchCancellationService.cancelByHost(host.getId(), match.getId(), NOT_ENOUGH_PLAYERS_REQUEST);
					canceled.countDown();
					await(release);
				}));
		assertThat(canceled.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> accepting = executor.submit(
				() -> catchThrowable(() -> matchApplicationService.accept(host.getId(), match.getId(), applicationId)));
		awaitBlockedOnLock();
		assertThat(accepting).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(accepting.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode())
						.isEqualTo(MatchApplicationErrorStatus.APPLICATION_NOT_PENDING));
		assertThat(applicationRow(applicationId).get("cancel_reason")).isEqualTo("MATCH_CANCELED");
		assertThat(occupiedSeats(match)).isZero();
	}

	@Test
	void underCapacityFollowUpIsRequiredFromTwentyFourHoursBeforeStartUntilSeatsFill() throws Exception {
		User host = activeUser(Gender.MALE);
		Match farMatch = recruitingMatch(host, 0, 1);
		Match nearMatch = underCapacityMatch(host, 0, 1);

		hostApplications(host, farMatch)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.recruitment.underCapacityFollowUpRequired").value(false));
		hostApplications(host, nearMatch)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.match.status").value("RECRUITING"))
				.andExpect(jsonPath("$.result.recruitment.recruitmentFilled").value(false))
				.andExpect(jsonPath("$.result.recruitment.underCapacityFollowUpRequired").value(true));

		confirmParticipant(host, nearMatch, apply(activeUser(Gender.FEMALE), nearMatch));

		hostApplications(host, nearMatch)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.match.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.recruitment.recruitmentFilled").value(true))
				.andExpect(jsonPath("$.result.recruitment.underCapacityFollowUpRequired").value(false));
		extendRecruitment(host, nearMatch)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_RECRUITING"));
		confirmMatch(host, farMatch)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_UNDER_CAPACITY"));
	}

	@Test
	void extendRecruitmentKeepsDeadlineAndRecruitingAndHidesFollowUp() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		confirmParticipant(host, match, apply(activeUser(Gender.FEMALE), match));
		Instant before = clock.instant().truncatedTo(ChronoUnit.MICROS);

		String body = extendRecruitment(host, match)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.matchId").value(match.getId()))
				.andExpect(jsonPath("$.result.status").value("RECRUITING"))
				.andExpect(jsonPath("$.result.recruitmentDeadline").value(match.getRecruitmentDeadline().toString()))
				.andReturn().getResponse().getContentAsString();

		Instant extendedAt = Instant.parse(JsonPath.read(body, "$.result.recruitmentExtendedAt"));
		assertThat(extendedAt).isAfterOrEqualTo(before).isBeforeOrEqualTo(clock.instant());
		Map<String, Object> row = jdbcTemplate.queryForMap(
				"SELECT status, recruitment_deadline, recruitment_extended_at FROM match WHERE id = ?", match.getId());
		assertThat(row.get("status")).isEqualTo("RECRUITING");
		assertThat(((Timestamp) row.get("recruitment_deadline")).toInstant()).isEqualTo(match.getRecruitmentDeadline());
		assertThat(((Timestamp) row.get("recruitment_extended_at")).toInstant()).isEqualTo(extendedAt);
		hostApplications(host, match)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.recruitment.underCapacityFollowUpRequired").value(false));
		extendRecruitment(host, match)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_UNDER_CAPACITY"));
		confirmMatch(host, match)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_UNDER_CAPACITY"));
		confirmParticipant(host, match, apply(activeUser(Gender.MALE), match));
		assertThat(occupiedSeats(match)).isEqualTo(2);
	}

	@Test
	void onlyHostCanChooseFollowUpForExistingMatch() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		User stranger = activeUser(Gender.FEMALE);

		for (String action : List.of("extend-recruitment", "confirm")) {
			followUp(stranger, match.getId(), action)
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("MATCH_NOT_HOST"))
					.andExpect(jsonPath("$.message").value("매치를 개설한 호스트만 인원 미달 후속 조치를 선택할 수 있습니다."));
			followUp(host, Long.MAX_VALUE, action)
					.andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));
			mvc.perform(post("/api/v1/host/matches/{matchId}/" + action, match.getId()))
					.andExpect(status().isUnauthorized());
		}

		assertThat(jdbcTemplate.queryForMap("SELECT status, recruitment_extended_at FROM match WHERE id = ?",
				match.getId())).containsEntry("status", "RECRUITING").containsEntry("recruitment_extended_at", null);
	}

	@Test
	void followUpIsClosedAfterRecruitmentDeadline() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		confirmParticipant(host, match, apply(activeUser(Gender.FEMALE), match));
		jdbcTemplate.update("UPDATE match SET recruitment_deadline = ? WHERE id = ?",
				Timestamp.from(clock.instant().minus(1, ChronoUnit.MINUTES)), match.getId());

		hostApplications(host, match)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.recruitment.underCapacityFollowUpRequired").value(false));
		extendRecruitment(host, match)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_RECRUITMENT_CLOSED"));
		confirmMatch(host, match)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_RECRUITMENT_CLOSED"));
		assertThat(matchStatus(match)).isEqualTo("RECRUITING");
	}

	@Test
	void confirmWithCurrentPlayersConfirmsMatchAndExpiresPendingApplications() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 2);
		User confirmedApplicant = activeUser(Gender.FEMALE);
		long confirmedId = apply(confirmedApplicant, match);
		confirmParticipant(host, match, confirmedId);
		User pendingApplicant = activeUser(Gender.MALE);
		long pendingId = apply(pendingApplicant, match);
		long otherPendingId = apply(activeUser(Gender.FEMALE), match);
		long rejectedId = apply(activeUser(Gender.FEMALE), match);
		reject(host, match, rejectedId).andExpect(status().isOk());
		Instant before = clock.instant().truncatedTo(ChronoUnit.MICROS);

		String body = confirmMatch(host, match)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.matchId").value(match.getId()))
				.andExpect(jsonPath("$.result.status").value("CONFIRMED"))
				.andReturn().getResponse().getContentAsString();

		Instant confirmedAt = Instant.parse(JsonPath.read(body, "$.result.confirmedAt"));
		assertThat(confirmedAt).isAfterOrEqualTo(before).isBeforeOrEqualTo(clock.instant());
		Map<String, Object> row = jdbcTemplate.queryForMap(
				"SELECT status, confirmed_at, confirmation_type FROM match WHERE id = ?", match.getId());
		assertThat(row.get("status")).isEqualTo("CONFIRMED");
		assertThat(((Timestamp) row.get("confirmed_at")).toInstant()).isEqualTo(confirmedAt);
		assertThat(row.get("confirmation_type")).isEqualTo("CURRENT_PLAYERS");
		assertThat(applicationStatus(confirmedId)).isEqualTo("CONFIRMED");
		assertThat(applicationStatus(pendingId)).isEqualTo("EXPIRED");
		assertThat(applicationStatus(otherPendingId)).isEqualTo("EXPIRED");
		assertThat(applicationStatus(rejectedId)).isEqualTo("REJECTED");
		hostApplications(host, match)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.match.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.recruitment.underCapacityFollowUpRequired").value(false))
				.andExpect(jsonPath("$.result.pendingApplications.length()").value(0))
				.andExpect(jsonPath("$.result.participants.length()").value(2))
				.andExpect(jsonPath("$.result.participants[1].applicationId").value(confirmedId));
		mvc.perform(get("/api/v1/users/me/applications/closed").header("Authorization", bearer(pendingApplicant)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].applicationId").value(pendingId))
				.andExpect(jsonPath("$.result.items[0].applicationStatus").value("EXPIRED"))
				.andExpect(jsonPath("$.result.items[0].closedAt").isNotEmpty());
		assertThat(catchThrowable(() -> apply(activeUser(Gender.MALE), match)))
				.isInstanceOfSatisfying(GeneralException.class, exception -> assertThat(exception.getCode())
						.isEqualTo(MatchErrorStatus.MATCH_NOT_RECRUITING));
		confirmMatch(host, match)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_RECRUITING"));
		extendRecruitment(host, match)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NOT_RECRUITING"));

		cancelMatch(host, match)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("CANCELED"));
		assertThat(applicationRow(confirmedId).get("cancel_reason")).isEqualTo("MATCH_CANCELED");
		assertThat(applicationStatus(pendingId)).isEqualTo("EXPIRED");
	}

	@Test
	void confirmRequiresAtLeastOneAcceptedParticipant() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		long pendingId = apply(activeUser(Gender.FEMALE), match);

		confirmMatch(host, match)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("MATCH_NO_PARTICIPANTS"));

		assertThat(matchStatus(match)).isEqualTo("RECRUITING");
		assertThat(applicationStatus(pendingId)).isEqualTo("PENDING");
	}

	@Test
	void concurrentExtendAndConfirmAllowOnlyOneFollowUp() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		confirmParticipant(host, match, apply(activeUser(Gender.FEMALE), match));
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Throwable>> results = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			results.add(executor.submit(() -> {
				start.await();
				return catchThrowable(() -> matchFollowUpService.extendRecruitment(host.getId(), match.getId()));
			}));
			results.add(executor.submit(() -> {
				start.await();
				return catchThrowable(() -> matchFollowUpService.confirmWithCurrentPlayers(host.getId(), match.getId()));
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
						.isIn(MatchErrorStatus.MATCH_NOT_RECRUITING, MatchErrorStatus.MATCH_NOT_UNDER_CAPACITY)));
		Map<String, Object> row = jdbcTemplate.queryForMap(
				"SELECT status, recruitment_extended_at, confirmed_at FROM match WHERE id = ?", match.getId());
		if ("CONFIRMED".equals(row.get("status"))) {
			assertThat(row.get("recruitment_extended_at")).isNull();
			assertThat(row.get("confirmed_at")).isNotNull();
		} else {
			assertThat(row.get("status")).isEqualTo("RECRUITING");
			assertThat(row.get("recruitment_extended_at")).isNotNull();
			assertThat(row.get("confirmed_at")).isNull();
		}
	}

	@Test
	void confirmWaitingOnPaymentConfirmCountsTheNewParticipant() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		accept(host, match, applicationId).andExpect(status().isOk());
		CountDownLatch paid = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchPaymentService.confirm(host.getId(), "127.0.0.1", applicationId);
					paid.countDown();
					await(release);
				}));
		assertThat(paid.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> confirming = executor.submit(() -> catchThrowable(
				() -> matchFollowUpService.confirmWithCurrentPlayers(host.getId(), match.getId())));
		awaitBlockedOnLock();
		assertThat(confirming).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(confirming.get(30, TimeUnit.SECONDS)).isNull();
		assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
		assertThat(applicationStatus(applicationId)).isEqualTo("CONFIRMED");
	}

	@Test
	void paymentConfirmWaitingOnConfirmWithCurrentPlayersSeesExpiredApplication() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 2);
		confirmParticipant(host, match, apply(activeUser(Gender.FEMALE), match));
		long awaitingId = apply(activeUser(Gender.FEMALE), match);
		accept(host, match, awaitingId).andExpect(status().isOk());
		CountDownLatch confirmed = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchFollowUpService.confirmWithCurrentPlayers(host.getId(), match.getId());
					confirmed.countDown();
					await(release);
				}));
		assertThat(confirmed.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> paying = executor.submit(
				() -> catchThrowable(() -> matchPaymentService.confirm(host.getId(), "127.0.0.1", awaitingId)));
		awaitBlockedOnLock();
		assertThat(paying).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(paying.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode())
						.isEqualTo(MatchApplicationErrorStatus.PAYMENT_NOT_AWAITING));
		assertThat(applicationStatus(awaitingId)).isEqualTo("EXPIRED");
		assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
		assertThat(occupiedSeats(match)).isEqualTo(1);
	}

	@Test
	void participantCancelWaitingOnConfirmWithCurrentPlayersKeepsTheMatchConfirmed() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 2);
		confirmParticipant(host, match, apply(activeUser(Gender.FEMALE), match));
		User participant = activeUser(Gender.FEMALE);
		long applicationId = apply(participant, match);
		confirmParticipant(host, match, applicationId);
		CountDownLatch confirmed = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchFollowUpService.confirmWithCurrentPlayers(host.getId(), match.getId());
					confirmed.countDown();
					await(release);
				}));
		assertThat(confirmed.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> canceling = executor.submit(() -> catchThrowable(() -> matchApplicationService.cancel(
				participant.getId(), applicationId, MatchApplicationCancelReason.CHANGE_OF_MIND)));
		awaitBlockedOnLock();
		assertThat(canceling).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(canceling.get(30, TimeUnit.SECONDS)).isNull();
		assertThat(applicationStatus(applicationId)).isEqualTo("CANCELED");
		assertThat(jdbcTemplate.queryForMap("SELECT status, confirmation_type FROM match WHERE id = ?", match.getId()))
				.containsEntry("status", "CONFIRMED").containsEntry("confirmation_type", "CURRENT_PLAYERS");
	}

	@Test
	void acceptAndApplyWaitingOnConfirmSeeConfirmedMatch() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 2);
		confirmParticipant(host, match, apply(activeUser(Gender.FEMALE), match));
		long pendingId = apply(activeUser(Gender.MALE), match);
		User lateApplicant = activeUser(Gender.FEMALE);
		CountDownLatch confirmed = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchFollowUpService.confirmWithCurrentPlayers(host.getId(), match.getId());
					confirmed.countDown();
					await(release);
				}));
		assertThat(confirmed.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> accepting = executor.submit(
				() -> catchThrowable(() -> matchApplicationService.accept(host.getId(), match.getId(), pendingId)));
		Future<Throwable> applying = executor.submit(() -> catchThrowable(() -> apply(lateApplicant, match)));
		awaitBlockedOnLock();
		assertThat(accepting).isNotDone();
		assertThat(applying).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(accepting.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode())
						.isEqualTo(MatchApplicationErrorStatus.APPLICATION_NOT_PENDING));
		assertThat(applying.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchErrorStatus.MATCH_NOT_RECRUITING));
		assertThat(applicationStatus(pendingId)).isEqualTo("EXPIRED");
		assertThat(occupiedSeats(match)).isEqualTo(1);
	}

	@Test
	void cancelRejectionWaitingOnConfirmSeesConfirmedMatch() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 2);
		confirmParticipant(host, match, apply(activeUser(Gender.FEMALE), match));
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		reject(host, match, applicationId).andExpect(status().isOk());
		CountDownLatch confirmed = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchFollowUpService.confirmWithCurrentPlayers(host.getId(), match.getId());
					confirmed.countDown();
					await(release);
				}));
		assertThat(confirmed.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> undoing = executor.submit(() -> catchThrowable(
				() -> matchApplicationService.cancelRejection(host.getId(), match.getId(), applicationId)));
		awaitBlockedOnLock();
		assertThat(undoing).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(undoing.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchErrorStatus.MATCH_NOT_RECRUITING));
		assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
		assertThat(applicationStatus(applicationId)).isEqualTo("REJECTED");
	}

	@Test
	void confirmWaitingOnCancelRejectionExpiresTheRestoredApplication() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 2);
		confirmParticipant(host, match, apply(activeUser(Gender.FEMALE), match));
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		reject(host, match, applicationId).andExpect(status().isOk());
		CountDownLatch restored = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchApplicationService.cancelRejection(host.getId(), match.getId(), applicationId);
					restored.countDown();
					await(release);
				}));
		assertThat(restored.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> confirming = executor.submit(() -> catchThrowable(
				() -> matchFollowUpService.confirmWithCurrentPlayers(host.getId(), match.getId())));
		awaitBlockedOnLock();
		assertThat(confirming).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(confirming.get(30, TimeUnit.SECONDS)).isNull();
		assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
		assertThat(applicationStatus(applicationId)).isEqualTo("EXPIRED");
	}

	@Test
	void confirmWaitingOnMatchCancelSeesCanceledMatch() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		confirmParticipant(host, match, apply(activeUser(Gender.FEMALE), match));
		CountDownLatch canceled = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchCancellationService.cancelByHost(host.getId(), match.getId(), NOT_ENOUGH_PLAYERS_REQUEST);
					canceled.countDown();
					await(release);
				}));
		assertThat(canceled.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> confirming = executor.submit(() -> catchThrowable(
				() -> matchFollowUpService.confirmWithCurrentPlayers(host.getId(), match.getId())));
		awaitBlockedOnLock();
		assertThat(confirming).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(confirming.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchErrorStatus.MATCH_NOT_RECRUITING));
		assertThat(jdbcTemplate.queryForMap("SELECT status, cancel_reason, confirmed_at FROM match WHERE id = ?",
				match.getId())).containsEntry("status", "CANCELED").containsEntry("cancel_reason", "NOT_ENOUGH_PLAYERS")
				.containsEntry("confirmed_at", null);
	}

	@Test
	void confirmWaitingOnParticipantCancelSeesNoParticipants() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		User participant = activeUser(Gender.FEMALE);
		long applicationId = apply(participant, match);
		confirmParticipant(host, match, applicationId);
		CountDownLatch canceled = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);

		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					matchApplicationService.cancel(participant.getId(), applicationId,
							MatchApplicationCancelReason.CHANGE_OF_MIND);
					canceled.countDown();
					await(release);
				}));
		assertThat(canceled.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> confirming = executor.submit(() -> catchThrowable(
				() -> matchFollowUpService.confirmWithCurrentPlayers(host.getId(), match.getId())));
		awaitBlockedOnLock();
		assertThat(confirming).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);

		assertThat(confirming.get(30, TimeUnit.SECONDS)).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchErrorStatus.MATCH_NO_PARTICIPANTS));
		assertThat(matchStatus(match)).isEqualTo("RECRUITING");
		assertThat(applicationStatus(applicationId)).isEqualTo("CANCELED");
	}

	@Test
	void hostConfirmWaitingOnFinalDeadlineFollowUpSeesConfirmedMatch() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		confirmParticipant(host, match, apply(activeUser(Gender.FEMALE), match));
		passFinalDeadline(match);

		Throwable failure = runWaitingOn(() -> finalDeadlineFollowUp.process(match.getId()),
				() -> matchFollowUpService.confirmWithCurrentPlayers(host.getId(), match.getId()));

		assertThat(failure).isInstanceOfSatisfying(GeneralException.class,
				exception -> assertThat(exception.getCode()).isEqualTo(MatchErrorStatus.MATCH_NOT_RECRUITING));
		assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
		assertThat(hostNotificationCount(host, match)).isEqualTo(1);
	}

	@Test
	void finalDeadlineFollowUpWaitingOnHostCancelLeavesTheCanceledMatch() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		confirmParticipant(host, match, applicationId);
		passFinalDeadline(match);

		Throwable failure = runWaitingOn(() -> matchCancellationService.cancelByHost(host.getId(), match.getId(),
				new MatchCancelRequest(MatchCancelReason.WEATHER, null)),
				() -> finalDeadlineFollowUp.process(match.getId()));

		assertThat(failure).isNull();
		assertThat(jdbcTemplate.queryForMap("SELECT status, cancel_reason FROM match WHERE id = ?", match.getId()))
				.containsEntry("status", "CANCELED").containsEntry("cancel_reason", "WEATHER");
		assertThat(applicationRow(applicationId).get("cancel_reason")).isEqualTo("MATCH_CANCELED");
		assertThat(hostNotificationCount(host, match)).isZero();
	}

	@Test
	void finalDeadlineFollowUpWaitingOnPaymentConfirmCountsTheNewParticipant() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		accept(host, match, applicationId).andExpect(status().isOk());
		passFinalDeadline(match);

		Throwable failure = runWaitingOn(() -> matchPaymentService.confirm(host.getId(), "127.0.0.1", applicationId),
				() -> finalDeadlineFollowUp.process(match.getId()));

		assertThat(failure).isNull();
		assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
		assertThat(applicationStatus(applicationId)).isEqualTo("CONFIRMED");
	}

	@Test
	void paymentConfirmWaitingOnFinalDeadlineCancelSeesExpiredApplication() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		long applicationId = apply(activeUser(Gender.FEMALE), match);
		accept(host, match, applicationId).andExpect(status().isOk());
		passFinalDeadline(match);
		jdbcTemplate.update("UPDATE match_application SET payment_due_at = ? WHERE id = ?",
				Timestamp.from(clock.instant()), applicationId);

		Throwable failure = runWaitingOn(() -> finalDeadlineFollowUp.process(match.getId()),
				() -> matchPaymentService.confirm(host.getId(), "127.0.0.1", applicationId));

		assertThat(failure).isInstanceOfSatisfying(GeneralException.class, exception -> assertThat(exception.getCode())
				.isEqualTo(MatchApplicationErrorStatus.PAYMENT_NOT_AWAITING));
		assertThat(jdbcTemplate.queryForMap("SELECT status, cancel_reason FROM match WHERE id = ?", match.getId()))
				.containsEntry("status", "CANCELED").containsEntry("cancel_reason", "NOT_ENOUGH_PLAYERS");
		assertThat(applicationRow(applicationId)).containsEntry("status", "EXPIRED").containsEntry("cancel_reason", null);
	}

	@Test
	void finalDeadlineFollowUpWaitingOnParticipantCancelCancelsTheMatch() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		User participant = activeUser(Gender.FEMALE);
		long applicationId = apply(participant, match);
		confirmParticipant(host, match, applicationId);
		passFinalDeadline(match);

		Throwable failure = runWaitingOn(() -> matchApplicationService.cancel(participant.getId(), applicationId,
				MatchApplicationCancelReason.CHANGE_OF_MIND), () -> finalDeadlineFollowUp.process(match.getId()));

		assertThat(failure).isNull();
		assertThat(jdbcTemplate.queryForMap("SELECT status, cancel_reason FROM match WHERE id = ?", match.getId()))
				.containsEntry("status", "CANCELED").containsEntry("cancel_reason", "NOT_ENOUGH_PLAYERS");
		assertThat(applicationRow(applicationId).get("cancel_reason")).isEqualTo("CHANGE_OF_MIND");
	}

	@Test
	void finalDeadlineFollowUpRunsOnceWhenTwoServersProcessTheSameMatch() throws Exception {
		User host = activeUser(Gender.MALE);
		Match match = underCapacityMatch(host, 1, 1);
		confirmParticipant(host, match, apply(activeUser(Gender.FEMALE), match));
		passFinalDeadline(match);

		Throwable failure = runWaitingOn(() -> finalDeadlineFollowUp.process(match.getId()),
				() -> finalDeadlineFollowUp.process(match.getId()));

		assertThat(failure).isNull();
		assertThat(matchStatus(match)).isEqualTo("CONFIRMED");
		assertThat(hostNotificationCount(host, match)).isEqualTo(1);
	}

	private ResultActions extendRecruitment(User user, Match match) throws Exception {
		return followUp(user, match.getId(), "extend-recruitment");
	}

	private ResultActions confirmMatch(User user, Match match) throws Exception {
		return followUp(user, match.getId(), "confirm");
	}

	private ResultActions followUp(User user, Long matchId, String action) throws Exception {
		return mvc.perform(post("/api/v1/host/matches/{matchId}/" + action, matchId)
				.header("Authorization", bearer(user)));
	}

	private ResultActions cancelMatch(User user, Match match) throws Exception {
		return cancelMatch(user, match, NOT_ENOUGH_PLAYERS);
	}

	private ResultActions cancelMatch(User user, Match match, String body) throws Exception {
		return mvc.perform(post("/api/v1/host/matches/{matchId}/cancel", match.getId())
				.header("Authorization", bearer(user))
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private ResultActions hostApplications(User user, Match match) throws Exception {
		return mvc.perform(get("/api/v1/host/matches/{matchId}/applications", match.getId())
				.header("Authorization", bearer(user)));
	}

	private ResultActions accept(User user, Match match, long applicationId) throws Exception {
		return mvc.perform(post("/api/v1/host/matches/{matchId}/applications/{id}/accept", match.getId(), applicationId)
				.header("Authorization", bearer(user)));
	}

	private void confirmParticipant(User host, Match match, long applicationId) throws Exception {
		accept(host, match, applicationId).andExpect(status().isOk());
		matchPaymentService.confirm(host.getId(), "127.0.0.1", applicationId);
	}

	private ResultActions reject(User user, Match match, long applicationId) throws Exception {
		return mvc.perform(post("/api/v1/host/matches/{matchId}/applications/{id}/reject", match.getId(), applicationId)
				.header("Authorization", bearer(user)));
	}

	private ResultActions cancelRejection(User user, Match match, long applicationId) throws Exception {
		return mvc.perform(post("/api/v1/host/matches/{matchId}/applications/{id}/cancel-rejection", match.getId(),
				applicationId).header("Authorization", bearer(user)));
	}

	private long apply(User applicant, Match match) {
		return matchApplicationService.apply(applicant.getId(), match.getId()).applicationId();
	}

	private long insertPendingApplication(Match match, User applicant) {
		return jdbcTemplate.queryForObject("""
				INSERT INTO match_application (match_id, applicant_user_id, applicant_gender, status,
				    refund_policy_agreed_at, accept_due_at, created_at, updated_at)
				VALUES (?, ?, ?, 'PENDING', now(), now() + interval '1 hour', now(), now())
				RETURNING id
				""", Long.class, match.getId(), applicant.getId(), applicant.getGender().name());
	}

	private String bearer(User user) {
		return "Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken();
	}

	private User activeUser(Gender gender) {
		User saved = userRepository.save(EntityFixtures.user(entityManager, nickname(), gender));
		userIds.add(saved.getId());
		return saved;
	}

	private Match recruitingMatch(User host, int maleRecruitCount, int femaleRecruitCount) {
		Match match = match(host, maleRecruitCount, femaleRecruitCount, clock.instant().plus(1, ChronoUnit.DAYS),
				clock.instant().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS));
		recruit(match);
		return match;
	}

	private Match underCapacityMatch(User host, int maleRecruitCount, int femaleRecruitCount) {
		Instant startsAt = clock.instant().plus(12, ChronoUnit.HOURS).truncatedTo(ChronoUnit.HOURS);
		Match match = match(host, maleRecruitCount, femaleRecruitCount, startsAt.minus(2, ChronoUnit.HOURS), startsAt);
		recruit(match);
		return match;
	}

	private Match match(User host, int maleRecruitCount, int femaleRecruitCount, Instant recruitmentDeadline,
			Instant startsAt) {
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
				.recruitmentDeadline(recruitmentDeadline)
				.preferredAgeGroups(Set.of(AgeGroup.TWENTIES))
				.build());
		matchIds.add(match.getId());
		return match;
	}

	private void passFinalDeadline(Match match) {
		Instant startsAt = clock.instant().plus(30, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.MICROS);
		jdbcTemplate.update("""
				UPDATE court_slot SET starts_at = ?, ends_at = ?
				WHERE id = (SELECT court_slot_id FROM match WHERE id = ?)
				""", Timestamp.from(startsAt), Timestamp.from(startsAt.plus(2, ChronoUnit.HOURS)), match.getId());
	}

	private int hostNotificationCount(User host, Match match) {
		return jdbcTemplate.queryForObject("""
				SELECT count(*) FROM notification
				WHERE match_id = ? AND recipient_user_id = ? AND type IN ('MATCH_CONFIRMED', 'MATCH_CANCELED')
				""", Integer.class, match.getId(), host.getId());
	}

	private Throwable runWaitingOn(Runnable first, Runnable second) throws Exception {
		CountDownLatch done = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(
				status -> {
					first.run();
					done.countDown();
					await(release);
				}));
		assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
		Future<Throwable> waiting = executor.submit(() -> catchThrowable(second::run));
		awaitBlockedOnLock();
		assertThat(waiting).isNotDone();
		release.countDown();
		holder.get(30, TimeUnit.SECONDS);
		return waiting.get(30, TimeUnit.SECONDS);
	}

	private void recruit(Match match) {
		jdbcTemplate.update("UPDATE match SET status = 'RECRUITING' WHERE id = ?", match.getId());
	}

	private Long userIdOf(long applicationId) {
		return jdbcTemplate.queryForObject("SELECT applicant_user_id FROM match_application WHERE id = ?",
				Long.class, applicationId);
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

	private int occupiedSeats(Match match) {
		return jdbcTemplate.queryForObject("""
				SELECT count(*) FROM match_application
				WHERE match_id = ? AND status = 'CONFIRMED'
				""", Integer.class, match.getId());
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
