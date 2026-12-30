package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.service.MatchApplicationExpiry;
import com.rallit.domain.match.service.MatchPaymentService;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class MatchProposalAcceptanceIntegrationTest extends IntegrationTestSupport {

	private static final String PAYMENT_INFO = """
			{"name": "홍길동", "phone": "01012345678", "privacyAgreed": true, "thirdPartyAgreed": true,
			"paymentTermsAgreed": true, "refundPolicyAgreed": true}
			""";

	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@Autowired private TokenSessionService sessions;
	@Autowired private MatchPaymentService payments;
	@Autowired private MatchApplicationExpiry expiry;
	@MockitoBean private Clock clock;

	private final AtomicReference<Instant> now = new AtomicReference<>();
	private Instant startsAt;
	private Court court;
	private User host;
	private User recipient;

	@BeforeEach
	void setUp() {
		now.set(Instant.now().truncatedTo(ChronoUnit.HOURS));
		when(clock.instant()).thenAnswer(call -> now.get());
		startsAt = now.get().plus(5, ChronoUnit.DAYS);
		court = EntityFixtures.court();
		entityManager.persist(court);
		host = member(Gender.MALE);
		recipient = member(Gender.FEMALE);
	}

	@Test
	void acceptsAProposalIntoAnApplicationAwaitingPayment() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		pass(Duration.ofHours(1));

		var result = accept(recipient, proposalId).andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("COMMON200"))
				.andExpect(jsonPath("$.result.proposalId").value(proposalId))
				.andExpect(jsonPath("$.result.matchId").value(matchId))
				.andExpect(jsonPath("$.result.proposalStatus").value("ACCEPTED"))
				.andExpect(jsonPath("$.result.applicationStatus").value("PAYMENT_PENDING"))
				.andExpect(jsonPath("$.result.paymentDueAt").value(now.get().plus(24, ChronoUnit.HOURS).toString()));

		long applicationId = longAt(result, "$.result.applicationId");
		assertThat(application(applicationId))
				.containsEntry("match_id", matchId)
				.containsEntry("applicant_user_id", recipient.getId())
				.containsEntry("applicant_gender", "FEMALE")
				.containsEntry("status", "PAYMENT_PENDING")
				.containsEntry("accepted_at", Timestamp.from(now.get()))
				.containsEntry("refund_policy_agreed_at", null);
		assertThat(proposal(proposalId))
				.containsEntry("status", "ACCEPTED")
				.containsEntry("responded_at", Timestamp.from(now.get()));
	}

	@ParameterizedTest
	@CsvSource({"26, 24", "25, 24", "24, 23", "2, 1"})
	void setsThePaymentDeadlineToTheEarlierOf24HoursAndOneHourBeforeTheMatch(int hoursToStart, int hoursToPay)
			throws Exception {
		long proposalId = propose(open(now.get().plus(hoursToStart, ChronoUnit.HOURS)));

		accept(recipient, proposalId).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.paymentDueAt").value(now.get().plus(hoursToPay, ChronoUnit.HOURS).toString()));
	}

	@Test
	void acceptsUntilJustBeforeTheReplyDeadline() throws Exception {
		long proposalId = propose(open(startsAt));

		pass(Duration.ofHours(24).minus(1, ChronoUnit.MICROS));

		accept(recipient, proposalId).andExpect(status().isOk());
	}

	@Test
	void refusesAtTheReplyDeadline() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);

		pass(Duration.ofHours(24));

		refuse(proposalId, "PROPOSAL_EXPIRED");
		assertThat(applicationStatuses(matchId)).isEmpty();
	}

	@Test
	void refusesAProposalIAlreadyAccepted() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		accept(recipient, proposalId).andExpect(status().isOk());

		refuse(proposalId, "PROPOSAL_NOT_PENDING");
		assertThat(applicationStatuses(matchId)).containsExactly("PAYMENT_PENDING");
	}

	@Test
	void refusesAProposalIRejectedEvenAfterTheMatchIsCanceled() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		perform(recipient, "/api/v1/proposals/" + proposalId + "/reject").andExpect(status().isOk());
		refuse(proposalId, "PROPOSAL_NOT_PENDING");

		cancelMatch(matchId);

		refuse(proposalId, "PROPOSAL_NOT_PENDING");
	}

	@Test
	void refusesWhenTheHostCanceledTheMatch() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		cancelMatch(matchId);

		refuse(proposalId, "MATCH_CANCELED");
	}

	@Test
	void refusesWhenTheHostConfirmedTheMatch() throws Exception {
		long matchId = open(now.get().plus(12, ChronoUnit.HOURS));
		save(matchId, member(Gender.MALE), MatchApplicationStatus.CONFIRMED);
		long proposalId = propose(matchId);
		perform(host, "/api/v1/host/matches/" + matchId + "/confirm").andExpect(status().isOk());

		refuse(proposalId, "MATCH_NOT_RECRUITING");
	}

	@Test
	void refusesAfterTheRecruitmentDeadline() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		jdbc.update("update match set recruitment_deadline = ? where id = ?", Timestamp.from(now.get()), matchId);

		refuse(proposalId, "MATCH_RECRUITMENT_CLOSED");
	}

	@Test
	void refusesWhenTheSeatForMyGenderIsTaken() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		save(matchId, member(Gender.FEMALE), MatchApplicationStatus.CONFIRMED);

		refuse(proposalId, "RECRUITMENT_FULL");
	}

	@ParameterizedTest
	@EnumSource(names = {"PAYMENT_PENDING", "PAYMENT_REPORTED", "CONFIRMED"})
	void refusesWhenIAlreadyTakePartInTheMatch(MatchApplicationStatus ongoing) throws Exception {
		long matchId = open(startsAt, 2);
		long proposalId = propose(matchId);
		save(matchId, recipient, ongoing);

		refuse(proposalId, "APPLICATION_DUPLICATED");
	}

	@Test
	void acceptsOnlyProposalsIReceived() throws Exception {
		long proposalId = propose(open(startsAt));

		for (User other : Set.of(host, member(Gender.FEMALE))) {
			accept(other, proposalId).andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("PROPOSAL_NOT_FOUND"));
		}
		accept(recipient, Long.MAX_VALUE).andExpect(status().isNotFound());
		mvc.perform(post("/api/v1/proposals/{proposalId}/accept", proposalId)).andExpect(status().isUnauthorized());
		assertThat(proposal(proposalId)).containsEntry("status", "PENDING");
	}

	@ParameterizedTest
	@CsvSource({"-2, PENDING", "-1, CANCELED", "0, CANCELED", "1, CANCELED", "2, PENDING"})
	void cancelsPendingApplicationsThatOverlapTheAcceptedMatch(int hoursApart, String expected) throws Exception {
		long proposalId = propose(open(startsAt));
		long otherId = save(open(startsAt.plus(hoursApart, ChronoUnit.HOURS)), recipient, MatchApplicationStatus.PENDING);

		accept(recipient, proposalId).andExpect(status().isOk());

		assertThat(application(otherId)).containsEntry("status", expected);
	}

	@Test
	void cancelsApplicationsForMatchesInsideOrAroundTheAcceptedMatch() throws Exception {
		long proposalId = propose(open(startsAt, startsAt.plus(4, ChronoUnit.HOURS)));
		long inside = save(open(startsAt.plus(1, ChronoUnit.HOURS)), recipient, MatchApplicationStatus.PENDING);
		long around = save(open(startsAt.minus(1, ChronoUnit.HOURS), startsAt.plus(5, ChronoUnit.HOURS)), recipient,
				MatchApplicationStatus.PENDING);

		accept(recipient, proposalId).andExpect(status().isOk());

		for (long applicationId : new long[] {inside, around}) {
			assertThat(application(applicationId))
					.containsEntry("status", "CANCELED")
					.containsEntry("cancel_reason", "SCHEDULE_CONFLICT")
					.containsEntry("canceled_at", Timestamp.from(now.get()))
					.containsEntry("closed_at", Timestamp.from(now.get()));
		}
		mvc.perform(get("/api/v1/users/me/applications/closed").header("Authorization", bearer(recipient)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.items[*].cancelReason").value(
						contains("SCHEDULE_CONFLICT", "SCHEDULE_CONFLICT")));
	}

	@ParameterizedTest
	@EnumSource(names = {"PAYMENT_PENDING", "PAYMENT_REPORTED", "CONFIRMED"})
	void keepsOverlappingApplicationsThatWereAlreadyAccepted(MatchApplicationStatus accepted) throws Exception {
		long proposalId = propose(open(startsAt));
		long otherId = save(open(startsAt), recipient, accepted);

		accept(recipient, proposalId).andExpect(status().isOk());

		assertThat(application(otherId)).containsEntry("status", accepted.name());
	}

	@Test
	void keepsOverlappingApplicationsOfOtherMembers() throws Exception {
		long proposalId = propose(open(startsAt));
		long otherId = save(open(startsAt), member(Gender.FEMALE), MatchApplicationStatus.PENDING);

		accept(recipient, proposalId).andExpect(status().isOk());

		assertThat(application(otherId)).containsEntry("status", "PENDING");
	}

	@Test
	void leavesOverlappingApplicationsPastTheirDeadlineToTheExpiryJob() throws Exception {
		long proposalId = propose(open(startsAt));
		long otherMatchId = open(startsAt);
		long otherId = save(otherMatchId, recipient, MatchApplicationStatus.PENDING);
		jdbc.update("update match_application set accept_due_at = ? where id = ?", Timestamp.from(now.get()), otherId);

		accept(recipient, proposalId).andExpect(status().isOk());
		assertThat(application(otherId)).containsEntry("status", "PENDING");

		expiry.expire(otherMatchId);
		assertThat(application(otherId)).containsEntry("status", "EXPIRED");
	}

	@Test
	void turnsMyPendingApplicationForTheSameMatchIntoTheAcceptedOne() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		Instant appliedAt = now.get();
		long applicationId = apply(matchId);
		pass(Duration.ofHours(1));

		accept(recipient, proposalId).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.applicationId").value(applicationId));

		assertThat(applicationStatuses(matchId)).containsExactly("PAYMENT_PENDING");
		assertThat(application(applicationId))
				.containsEntry("refund_policy_agreed_at", Timestamp.from(appliedAt))
				.containsEntry("accepted_at", Timestamp.from(now.get()));
	}

	@Test
	void acceptsWithMyPendingApplicationPastItsOwnDeadline() throws Exception {
		long matchId = open(startsAt);
		long applicationId = apply(matchId);
		jdbc.update("update match_application set accept_due_at = ? where id = ?", Timestamp.from(now.get()), applicationId);
		long proposalId = saveProposal(matchId);

		accept(recipient, proposalId).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.applicationId").value(applicationId));
	}

	@Test
	void closesTheProposalAsAcceptedWhenTheHostAcceptsMyApplication() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		long applicationId = apply(matchId);

		answer(matchId, applicationId, "accept").andExpect(status().isOk());

		assertThat(proposal(proposalId)).containsEntry("status", "ACCEPTED")
				.containsEntry("responded_at", Timestamp.from(now.get()));
		assertThat(hostNotifications()).containsExactly("APPLICATION_RECEIVED");
		refuse(proposalId, "PROPOSAL_NOT_PENDING");
	}

	@Test
	void expiresTheProposalWhenTheHostRejectsMyApplication() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		long applicationId = apply(matchId);

		answer(matchId, applicationId, "reject").andExpect(status().isOk());

		assertThat(proposal(proposalId)).containsEntry("status", "EXPIRED");
		refuse(proposalId, "PROPOSAL_EXPIRED");
	}

	@ParameterizedTest
	@CsvSource({"accept", "reject"})
	void keepsAnOverdueProposalWhenTheHostAnswersMyApplication(String hostAnswer) throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		pass(Duration.ofHours(23));
		long applicationId = apply(matchId);
		pass(Duration.ofHours(1));

		answer(matchId, applicationId, hostAnswer).andExpect(status().isOk());

		assertThat(proposal(proposalId)).containsEntry("status", "PENDING").containsEntry("responded_at", null);
	}

	@Test
	void neverLetsAMemberInThroughAProposalOlderThanTheHostsRejection() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		perform(recipient, "/api/v1/proposals/" + proposalId + "/reject").andExpect(status().isOk());
		long applicationId = apply(matchId);
		answer(matchId, applicationId, "reject").andExpect(status().isOk());
		perform(recipient, "/api/v1/proposals/" + proposalId + "/cancel-rejection").andExpect(status().isOk());

		refuse(proposalId, "APPLICATION_REJECTED");
		assertThat(applicationStatuses(matchId)).containsExactly("REJECTED");
	}

	@Test
	void acceptsAProposalSentAfterTheHostRejectedMyApplication() throws Exception {
		long matchId = open(startsAt);
		long rejectedId = apply(matchId);
		answer(matchId, rejectedId, "reject").andExpect(status().isOk());
		pass(Duration.ofMinutes(1));
		long proposalId = propose(matchId);

		accept(recipient, proposalId).andExpect(status().isOk());

		assertThat(applicationStatuses(matchId)).containsExactly("REJECTED", "PAYMENT_PENDING");
	}

	@Test
	void refusesToUndoARejectionOnceTheMemberAcceptedALaterProposal() throws Exception {
		long matchId = open(startsAt);
		long rejectedId = apply(matchId);
		answer(matchId, rejectedId, "reject").andExpect(status().isOk());
		pass(Duration.ofMinutes(1));
		accept(recipient, propose(matchId)).andExpect(status().isOk());

		answer(matchId, rejectedId, "cancel-rejection").andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("APPLICATION_DUPLICATED"));
	}

	@Test
	void continuesLikeAnApplicationTheHostAccepted() throws Exception {
		long matchId = open(startsAt);
		long applicationId = longAt(accept(recipient, propose(matchId)), "$.result.applicationId");

		mvc.perform(get("/api/v1/applications/{applicationId}", applicationId).header("Authorization", bearer(recipient)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("PAYMENT_PENDING"))
				.andExpect(jsonPath("$.result.refundPolicyAgreedAt").doesNotExist())
				.andExpect(jsonPath("$.result.payment.paymentDueAt")
						.value(now.get().plus(24, ChronoUnit.HOURS).toString()));
		perform(recipient, "/api/v1/applications/" + applicationId + "/payment-info", PAYMENT_INFO)
				.andExpect(status().isOk());
		perform(recipient, "/api/v1/applications/" + applicationId + "/report-payment").andExpect(status().isOk());
		payments.confirm(host.getId(), applicationId);
		perform(recipient, "/api/v1/applications/" + applicationId + "/cancel", "{\"reason\": \"OTHER\"}")
				.andExpect(status().isOk());

		assertThat(applicationStatuses(matchId)).containsExactly("CANCELED");
	}

	@Test
	void letsTheHostProposeAgainAfterTheMemberLeftOrMissedThePayment() throws Exception {
		long matchId = open(startsAt);
		long canceledId = longAt(accept(recipient, propose(matchId)), "$.result.applicationId");
		perform(recipient, "/api/v1/applications/" + canceledId + "/cancel", "{\"reason\": \"OTHER\"}")
				.andExpect(status().isOk());

		accept(recipient, propose(matchId)).andExpect(status().isOk());
		pass(Duration.ofHours(24));
		expiry.expire(matchId);

		accept(recipient, propose(matchId)).andExpect(status().isOk());
		assertThat(applicationStatuses(matchId)).containsExactly("CANCELED", "EXPIRED", "PAYMENT_PENDING");
	}

	@Test
	void showsTheAcceptedProposalInBothLists() throws Exception {
		long proposalId = propose(open(startsAt));
		accept(recipient, proposalId).andExpect(status().isOk());

		for (var list : Map.of(recipient, "received", host, "sent").entrySet()) {
			mvc.perform(get("/api/v1/users/me/proposals/" + list.getValue())
							.header("Authorization", bearer(list.getKey())))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.result.items[0].proposalId").value(proposalId))
					.andExpect(jsonPath("$.result.items[0].proposalStatus").value("ACCEPTED"));
		}
	}

	private void refuse(long proposalId, String code) throws Exception {
		accept(recipient, proposalId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(code));
	}

	private ResultActions accept(User user, long proposalId) throws Exception {
		return perform(user, "/api/v1/proposals/" + proposalId + "/accept");
	}

	private ResultActions answer(long matchId, long applicationId, String answer) throws Exception {
		return perform(host, "/api/v1/host/matches/" + matchId + "/applications/" + applicationId + "/" + answer);
	}

	private void cancelMatch(long matchId) throws Exception {
		perform(host, "/api/v1/host/matches/" + matchId + "/cancel", "{\"reason\": \"WEATHER\"}")
				.andExpect(status().isOk());
	}

	private long propose(long matchId) throws Exception {
		return longAt(perform(host, "/api/v1/proposals",
				"{\"recipientUserId\": " + recipient.getId() + ", \"matchId\": " + matchId + "}")
				.andExpect(status().isCreated()), "$.result.proposalId");
	}

	private long apply(long matchId) throws Exception {
		return longAt(perform(recipient, "/api/v1/matches/" + matchId + "/applications", "{\"refundPolicyAgreed\": true}")
				.andExpect(status().isCreated()), "$.result.applicationId");
	}

	private ResultActions perform(User user, String path) throws Exception {
		return mvc.perform(post(path).header("Authorization", bearer(user)));
	}

	private ResultActions perform(User user, String path, String body) throws Exception {
		return mvc.perform(post(path).header("Authorization", bearer(user))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private static long longAt(ResultActions actions, String path) throws Exception {
		String body = actions.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, path)).longValue();
	}

	private void pass(Duration duration) {
		now.updateAndGet(time -> time.plus(duration));
	}

	private Map<String, Object> application(long applicationId) {
		entityManager.flush();
		return jdbc.queryForMap("select * from match_application where id = ?", applicationId);
	}

	private Map<String, Object> proposal(long proposalId) {
		entityManager.flush();
		return jdbc.queryForMap("select * from match_proposal where id = ?", proposalId);
	}

	private List<String> applicationStatuses(long matchId) {
		entityManager.flush();
		return jdbc.queryForList("select status from match_application where match_id = ? order by id", String.class,
				matchId);
	}

	private List<String> hostNotifications() {
		entityManager.flush();
		return jdbc.queryForList("select type from notification where recipient_user_id = ? order by id", String.class,
				host.getId());
	}

	private long saveProposal(long matchId) {
		return jdbc.queryForObject("""
				insert into match_proposal (match_id, recipient_user_id, status, reply_due_at, created_at, updated_at)
				values (?, ?, 'PENDING', ?, ?, ?) returning id
				""", Long.class, matchId, recipient.getId(), Timestamp.from(now.get().plus(1, ChronoUnit.HOURS)),
				Timestamp.from(now.get()), Timestamp.from(now.get()));
	}

	private long save(long matchId, User applicant, MatchApplicationStatus status) {
		var application = MatchApplication.create(entityManager.getReference(Match.class, matchId),
				entityManager.find(User.class, applicant.getId()), now.get(), now.get().plus(Duration.ofDays(1)));
		entityManager.persist(application);
		entityManager.flush();
		jdbc.update("update match_application set status = ? where id = ?", status.name(), application.getId());
		entityManager.clear();
		return application.getId();
	}

	private long open(Instant start) {
		return open(start, 1);
	}

	private long open(Instant start, int femaleRecruitCount) {
		return open(start, start.plus(2, ChronoUnit.HOURS), femaleRecruitCount);
	}

	private long open(Instant start, Instant end) {
		return open(start, end, 1);
	}

	private long open(Instant start, Instant end, int femaleRecruitCount) {
		var opener = entityManager.getReference(User.class, host.getId());
		var slot = CourtSlot.builder().court(entityManager.getReference(Court.class, court.getId())).registrant(opener)
				.courtNumber(UUID.randomUUID().toString().substring(0, 8)).startsAt(start).endsAt(end).build();
		entityManager.persist(slot);
		var match = Match.builder().courtSlot(slot).host(opener).matchTypes(Set.of(MatchType.SINGLES))
				.maleRecruitCount(1).femaleRecruitCount(femaleRecruitCount).participationFee(10000)
				.recruitmentDeadline(start.minus(1, ChronoUnit.HOURS)).build();
		entityManager.persist(match);
		entityManager.flush();
		return match.getId();
	}

	private User member(Gender gender) {
		var user = EntityFixtures.user(entityManager, "수락" + UUID.randomUUID().toString().substring(0, 8), gender);
		entityManager.persist(user);
		entityManager.flush();
		return user;
	}

	private String bearer(User user) {
		entityManager.flush();
		entityManager.clear();
		return "Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken();
	}
}
