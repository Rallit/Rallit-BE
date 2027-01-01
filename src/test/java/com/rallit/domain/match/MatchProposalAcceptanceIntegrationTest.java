package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.junit.jupiter.params.provider.ValueSource;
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
		Instant replyDueAt = now.get().plus(24, ChronoUnit.HOURS);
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
				.containsEntry("accept_due_at", Timestamp.from(replyDueAt))
				.containsEntry("accepted_at", Timestamp.from(now.get()))
				.containsEntry("refund_policy_agreed_at", null);
		assertThat(proposal(proposalId))
				.containsEntry("status", "ACCEPTED")
				.containsEntry("responded_at", Timestamp.from(now.get()));
	}

	@ParameterizedTest
	@CsvSource({"27, 24", "26, 24", "25, 23", "3, 1"})
	void setsThePaymentDeadlineToTheEarlierOf24HoursAndTwoHoursBeforeTheMatch(int hoursToStart, int hoursToPay)
			throws Exception {
		long proposalId = propose(open(now.get().plus(hoursToStart, ChronoUnit.HOURS)));

		accept(recipient, proposalId).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.paymentDueAt").value(now.get().plus(hoursToPay, ChronoUnit.HOURS).toString()));
	}

	@ParameterizedTest
	@CsvSource({"120, 24", "3, 1"})
	void acceptsUntilJustBeforeTheReplyDeadline(int hoursToStart, int hoursToReply) throws Exception {
		long proposalId = propose(open(now.get().plus(hoursToStart, ChronoUnit.HOURS)));

		pass(Duration.ofHours(hoursToReply).minus(1, ChronoUnit.MICROS));

		accept(recipient, proposalId).andExpect(status().isOk());
	}

	@ParameterizedTest
	@CsvSource({"120, 24", "3, 1"})
	void refusesAtTheReplyDeadline(int hoursToStart, int hoursToReply) throws Exception {
		long matchId = open(now.get().plus(hoursToStart, ChronoUnit.HOURS));
		long proposalId = propose(matchId);

		pass(Duration.ofHours(hoursToReply));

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
	void refusesAProposalIRejected() throws Exception {
		long proposalId = propose(open(startsAt));
		answerProposal(proposalId, "reject");

		refuse(proposalId, "PROPOSAL_NOT_PENDING");
	}

	@Test
	void refusesAProposalIRejectedEvenAfterTheMatchIsCanceled() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		answerProposal(proposalId, "reject");
		cancelMatch(matchId);

		refuse(proposalId, "PROPOSAL_NOT_PENDING");
	}

	@Test
	void acceptsAProposalAfterIUndidMyRejection() throws Exception {
		long proposalId = propose(open(startsAt));
		answerProposal(proposalId, "reject");
		answerProposal(proposalId, "cancel-rejection");

		accept(recipient, proposalId).andExpect(status().isOk());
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
	void hidesTheProposalFromTheHostWhoSentIt() throws Exception {
		notFound(host, propose(open(startsAt)));
	}

	@Test
	void hidesTheProposalFromOtherMembers() throws Exception {
		notFound(member(Gender.FEMALE), propose(open(startsAt)));
	}

	@Test
	void refusesAProposalThatDoesNotExist() throws Exception {
		notFound(recipient, Long.MAX_VALUE);
	}

	@Test
	void requiresAToken() throws Exception {
		mvc.perform(post("/api/v1/proposals/{proposalId}/accept", propose(open(startsAt))))
				.andExpect(status().isUnauthorized());
	}

	@ParameterizedTest
	@CsvSource({"-2, PENDING", "-1, CANCELED", "0, CANCELED", "1, CANCELED", "2, PENDING"})
	void cancelsPendingApplicationsThatOverlapTheAcceptedMatch(int hoursApart, String expected) throws Exception {
		long proposalId = propose(open(startsAt));
		long otherId = save(open(startsAt.plus(hoursApart, ChronoUnit.HOURS)), recipient, MatchApplicationStatus.PENDING);

		accept(recipient, proposalId).andExpect(status().isOk());

		assertThat(application(otherId)).containsEntry("status", expected);
	}

	@ParameterizedTest
	@CsvSource({"1, 3", "-1, 5"})
	void cancelsApplicationsForMatchesInsideOrAroundTheAcceptedMatch(int fromHour, int toHour) throws Exception {
		long proposalId = propose(open(startsAt, startsAt.plus(4, ChronoUnit.HOURS)));
		long otherId = save(open(startsAt.plus(fromHour, ChronoUnit.HOURS), startsAt.plus(toHour, ChronoUnit.HOURS)),
				recipient, MatchApplicationStatus.PENDING);

		accept(recipient, proposalId).andExpect(status().isOk());

		assertThat(application(otherId))
				.containsEntry("status", "CANCELED")
				.containsEntry("cancel_reason", "SCHEDULE_CONFLICT")
				.containsEntry("canceled_at", Timestamp.from(now.get()))
				.containsEntry("closed_at", Timestamp.from(now.get()));
	}

	@Test
	void showsTheCanceledApplicationInMyClosedList() throws Exception {
		long proposalId = propose(open(startsAt));
		long otherId = save(open(startsAt), recipient, MatchApplicationStatus.PENDING);

		accept(recipient, proposalId).andExpect(status().isOk());

		mvc.perform(get("/api/v1/users/me/applications/closed").header("Authorization", bearer(recipient)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].applicationId").value(otherId))
				.andExpect(jsonPath("$.result.items[0].cancelReason").value("SCHEDULE_CONFLICT"));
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
	void showsWhenIWasProposedToOnAnApplicationCreatedByAccepting() throws Exception {
		long proposalId = propose(open(startsAt));
		Instant proposedAt = proposedAt(proposalId);
		pass(Duration.ofHours(1));

		long applicationId = longAt(accept(recipient, proposalId), "$.result.applicationId");

		applicationDetail(applicationId)
				.andExpect(jsonPath("$.result.proposedAt").value(proposedAt.toString()))
				.andExpect(jsonPath("$.result.acceptedAt").value(now.get().toString()));
	}

	@Test
	void showsWhenIWasProposedToOnMyOwnApplicationAfterAccepting() throws Exception {
		long matchId = open(startsAt);
		long applicationId = apply(matchId);
		long proposalId = saveProposal(matchId);
		applicationDetail(applicationId).andExpect(jsonPath("$.result.proposedAt").doesNotExist());

		accept(recipient, proposalId).andExpect(status().isOk());

		applicationDetail(applicationId)
				.andExpect(jsonPath("$.result.proposedAt").value(proposedAt(proposalId).toString()));
	}

	@Test
	void omitsTheProposedTimeWhenTheHostAcceptsMyApplication() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		long applicationId = apply(matchId);

		answer(matchId, applicationId, "accept").andExpect(status().isOk());

		assertThat(proposal(proposalId)).containsEntry("status", "ACCEPTED");
		applicationDetail(applicationId)
				.andExpect(jsonPath("$.result.status").value("PAYMENT_PENDING"))
				.andExpect(jsonPath("$.result.proposedAt").doesNotExist());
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
	void leavesOtherMembersAndOtherMatchesProposalsWhenTheHostAnswersMyApplication(String hostAnswer) throws Exception {
		long matchId = open(startsAt, 2);
		propose(matchId);
		long anotherMembersId = propose(matchId, member(Gender.FEMALE));
		long anotherMatchsId = propose(open(startsAt.plus(1, ChronoUnit.DAYS)));

		answer(matchId, apply(matchId), hostAnswer).andExpect(status().isOk());

		assertThat(proposal(anotherMembersId)).containsEntry("status", "PENDING");
		assertThat(proposal(anotherMatchsId)).containsEntry("status", "PENDING");
	}

	@Test
	void acceptsTheProposalAfterICanceledMyOwnApplication() throws Exception {
		long matchId = open(startsAt);
		long proposalId = propose(matchId);
		cancel(apply(matchId));

		accept(recipient, proposalId).andExpect(status().isOk());

		assertThat(applicationStatuses(matchId)).containsExactly("CANCELED", "PAYMENT_PENDING");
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
		answerProposal(proposalId, "reject");
		long applicationId = apply(matchId);
		answer(matchId, applicationId, "reject").andExpect(status().isOk());
		answerProposal(proposalId, "cancel-rejection");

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
		payments.confirm(host.getId(), "127.0.0.1", applicationId);
		cancel(applicationId);

		assertThat(applicationStatuses(matchId)).containsExactly("CANCELED");
	}

	@Test
	void letsTheHostProposeAgainAfterTheMemberLeft() throws Exception {
		long matchId = open(startsAt);
		cancel(longAt(accept(recipient, propose(matchId)), "$.result.applicationId"));

		accept(recipient, propose(matchId)).andExpect(status().isOk());

		assertThat(applicationStatuses(matchId)).containsExactly("CANCELED", "PAYMENT_PENDING");
	}

	@Test
	void letsTheHostProposeAgainAfterTheMemberMissedThePayment() throws Exception {
		long matchId = open(startsAt);
		accept(recipient, propose(matchId)).andExpect(status().isOk());
		pass(Duration.ofHours(24));
		expiry.expire(matchId);

		accept(recipient, propose(matchId)).andExpect(status().isOk());

		assertThat(applicationStatuses(matchId)).containsExactly("EXPIRED", "PAYMENT_PENDING");
	}

	@ParameterizedTest
	@ValueSource(strings = {"received", "sent"})
	void keepsTheAcceptedProposalAsAcceptedWhenTheHostProposesAgain(String list) throws Exception {
		long matchId = open(startsAt);
		long acceptedId = propose(matchId);
		cancel(longAt(accept(recipient, acceptedId), "$.result.applicationId"));
		long againId = propose(matchId);

		proposals(list).andExpect(jsonPath("$.result.items[0].proposalId").value(againId))
				.andExpect(jsonPath("$.result.items[0].proposalStatus").value("PENDING"))
				.andExpect(jsonPath("$.result.items[1].proposalId").value(acceptedId))
				.andExpect(jsonPath("$.result.items[1].proposalStatus").value("ACCEPTED"));
	}

	@Test
	void refusesTheOldProposalAsAnsweredAfterTheHostProposedAgain() throws Exception {
		long matchId = open(startsAt);
		long acceptedId = propose(matchId);
		cancel(longAt(accept(recipient, acceptedId), "$.result.applicationId"));
		propose(matchId);

		refuse(acceptedId, "PROPOSAL_NOT_PENDING");
	}

	@Test
	void tellsTheHostThatTheNewProposalIsStillWaiting() throws Exception {
		long matchId = open(startsAt);
		cancel(longAt(accept(recipient, propose(matchId)), "$.result.applicationId"));
		propose(matchId);

		mvc.perform(get("/api/v1/host/matches").param("recipientUserId", recipient.getId().toString())
						.header("Authorization", bearer(host)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].proposalBlockReason").value("PROPOSAL_DUPLICATED"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"received", "sent"})
	void showsTheAcceptedProposalInBothLists(String list) throws Exception {
		long proposalId = propose(open(startsAt));
		accept(recipient, proposalId).andExpect(status().isOk());

		proposals(list).andExpect(jsonPath("$.result.items[0].proposalId").value(proposalId))
				.andExpect(jsonPath("$.result.items[0].proposalStatus").value("ACCEPTED"));
	}

	private ResultActions applicationDetail(long applicationId) throws Exception {
		entityManager.flush();
		entityManager.clear();
		return mvc.perform(get("/api/v1/applications/{applicationId}", applicationId)
				.header("Authorization", bearer(recipient))).andExpect(status().isOk());
	}

	private Instant proposedAt(long proposalId) {
		return ((Timestamp) proposal(proposalId).get("created_at")).toInstant();
	}

	private ResultActions proposals(String list) throws Exception {
		return mvc.perform(get("/api/v1/users/me/proposals/" + list)
				.header("Authorization", bearer(list.equals("sent") ? host : recipient))).andExpect(status().isOk());
	}

	private void notFound(User user, long proposalId) throws Exception {
		accept(user, proposalId).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PROPOSAL_NOT_FOUND"));
	}

	private void answerProposal(long proposalId, String answer) throws Exception {
		perform(recipient, "/api/v1/proposals/" + proposalId + "/" + answer).andExpect(status().isOk());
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

	private void cancel(long applicationId) throws Exception {
		perform(recipient, "/api/v1/applications/" + applicationId + "/cancel", "{\"reason\": \"OTHER\"}")
				.andExpect(status().isOk());
	}

	private long propose(long matchId) throws Exception {
		return propose(matchId, recipient);
	}

	private long propose(long matchId, User to) throws Exception {
		return longAt(perform(host, "/api/v1/proposals",
				"{\"recipientUserId\": " + to.getId() + ", \"matchId\": " + matchId + "}")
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
				.recruitmentDeadline(start.minus(2, ChronoUnit.HOURS)).build();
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
