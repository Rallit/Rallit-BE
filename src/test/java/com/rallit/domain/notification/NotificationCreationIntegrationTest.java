package com.rallit.domain.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.service.MatchPaymentService;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class NotificationCreationIntegrationTest extends IntegrationTestSupport {

	private static final Instant STARTS_AT = Instant.parse("2026-12-23T05:00:00Z");
	private static final String BODY = "12.23(수) 14시 · 장충 테니스장";

	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@Autowired private AreaRepository areas;
	@Autowired private TokenSessionService sessions;
	@Autowired private MatchPaymentService payments;
	@MockitoBean private Clock clock;

	private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-20T03:00:00Z"));
	private Court court;
	private User host;
	private User member;

	@BeforeEach
	void setUp() {
		when(clock.instant()).thenAnswer(call -> now.get());
		court = Court.builder().area(areas.findByCode("11440").orElseThrow()).name("장충 테니스장").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		host = member("호스트", Gender.MALE);
		member = member("테니스초보", Gender.FEMALE);
	}

	@Test
	void tellsTheHostAboutANewApplication() throws Exception {
		long matchId = open(STARTS_AT);

		long applicationId = apply(member, matchId);

		assertThat(notifications(host)).containsExactly(
				new Row("APPLICATION_RECEIVED", "테니스초보님이 매치를 신청했어요", BODY, matchId, applicationId, null));
		assertThat(notifications(member)).isEmpty();
		assertThat(jdbc.queryForMap("select created_at, read_at from notification where recipient_user_id = ?", host.getId()))
				.containsEntry("created_at", Timestamp.from(now.get())).containsEntry("read_at", null);
	}

	@ParameterizedTest
	@CsvSource({"accept, APPLICATION_ACCEPTED, 호스트가 신청을 수락했어요, 12.21(월) 12:00까지 참가비를 입금해 주세요.",
			"reject, APPLICATION_REJECTED, 호스트가 신청을 거절했어요, 12.23(수) 14시 · 장충 테니스장"})
	void tellsTheApplicantAboutTheDecision(String decision, String type, String title, String body) throws Exception {
		long matchId = open(STARTS_AT);
		long applicationId = apply(member, matchId);

		decide(matchId, applicationId, decision);

		assertThat(notifications(member)).containsExactly(new Row(type, title, body, matchId, applicationId, null));
		assertThat(types(host)).containsExactly("APPLICATION_RECEIVED");
	}

	@Test
	void removesTheRejectionNoticeWhenTheHostUndoesIt() throws Exception {
		long matchId = open(STARTS_AT);
		long applicationId = apply(member, matchId);
		var rejected = new Row("APPLICATION_REJECTED", "호스트가 신청을 거절했어요", BODY, matchId, applicationId, null);

		decide(matchId, applicationId, "reject");
		assertThat(notifications(member)).containsExactly(rejected);

		decide(matchId, applicationId, "cancel-rejection");
		assertThat(notifications(member)).isEmpty();
		assertThat(types(host)).containsExactly("APPLICATION_RECEIVED");

		decide(matchId, applicationId, "reject");
		assertThat(notifications(member)).containsExactly(rejected);
	}

	@Test
	void tellsTheApplicantThatTheParticipationIsConfirmedWhenThePaymentIsConfirmed() throws Exception {
		long matchId = open(STARTS_AT);
		long applicationId = apply(member, matchId);

		confirmParticipant(matchId, applicationId);

		assertThat(notifications(member)).last().isEqualTo(
				new Row("PARTICIPATION_CONFIRMED", "참가가 확정됐어요", BODY, matchId, applicationId, null));
		assertThat(types(host)).containsExactly("APPLICATION_RECEIVED");
	}

	@Test
	void tellsTheHostOnceWhenAConfirmedParticipantLeaves() throws Exception {
		long matchId = open(STARTS_AT);
		long applicationId = apply(member, matchId);
		confirmParticipant(matchId, applicationId);

		cancelApplication(applicationId);
		cancelApplication(applicationId);

		assertThat(notifications(host)).hasSize(2).last().isEqualTo(
				new Row("PARTICIPATION_CANCELED", "테니스초보님이 참가를 취소했어요", BODY, matchId, applicationId, null));
	}

	@ParameterizedTest
	@ValueSource(strings = {"PENDING", "PAYMENT_PENDING", "PAYMENT_REPORTED"})
	void doesNotTellTheHostWhenAnUnconfirmedApplicationIsWithdrawn(String status) throws Exception {
		long applicationId = apply(member, open(STARTS_AT));
		entityManager.flush();
		jdbc.update("update match_application set status = ? where id = ?", status, applicationId);

		cancelApplication(applicationId);

		assertThat(types(host)).containsExactly("APPLICATION_RECEIVED");
	}

	@Test
	void tellsTheHostAgainWhenTheSameMemberReapplies() throws Exception {
		long matchId = open(STARTS_AT);
		cancelApplication(apply(member, matchId));

		long secondId = apply(member, matchId);

		assertThat(notifications(host)).hasSize(2).last()
				.satisfies(row -> assertThat(row.applicationId()).isEqualTo(secondId));
	}

	@Test
	void tellsOnlyConfirmedParticipantsThatTheMatchIsConfirmed() throws Exception {
		long matchId = open(STARTS_AT);
		long confirmedId = apply(member, matchId);
		confirmParticipant(matchId, confirmedId);
		var waiting = member("대기자", Gender.MALE);
		long waitingId = apply(waiting, matchId);
		now.set(STARTS_AT.minus(Duration.ofHours(20)));

		perform(host, "/api/v1/host/matches/" + matchId + "/confirm", "");

		assertThat(notifications(member)).last()
				.isEqualTo(new Row("MATCH_CONFIRMED", "매치가 확정됐어요", BODY, matchId, confirmedId, null));
		assertThat(notifications(waiting)).containsExactly(new Row("APPLICATION_EXPIRED",
				"호스트가 지금 인원으로 매치를 확정해 신청이 만료됐어요", BODY, matchId, waitingId, null));
		assertThat(types(host)).doesNotContain("MATCH_CONFIRMED");
	}

	@Test
	void tellsParticipantsAndWaitingApplicantsThatTheMatchIsCanceled() throws Exception {
		long matchId = open(STARTS_AT);
		long confirmedId = apply(member, matchId);
		confirmParticipant(matchId, confirmedId);
		var waiting = member("대기자", Gender.MALE);
		long waitingId = apply(waiting, matchId);
		var rejected = member("거절당함", Gender.MALE);
		decide(matchId, apply(rejected, matchId), "reject");
		var left = member("취소함", Gender.MALE);
		cancelApplication(left, apply(left, matchId));
		var proposed = member("제안받음", Gender.MALE);
		propose(proposed, matchId);

		perform(host, "/api/v1/host/matches/" + matchId + "/cancel", "{\"reason\":\"WEATHER\"}");

		assertThat(notifications(member)).last()
				.isEqualTo(new Row("MATCH_CANCELED", "매치가 취소됐어요", BODY, matchId, confirmedId, null));
		assertThat(notifications(waiting)).containsExactly(
				new Row("MATCH_CANCELED", "매치가 취소됐어요", BODY, matchId, waitingId, null));
		for (User other : List.of(host, rejected, left, proposed)) {
			assertThat(types(other)).doesNotContain("MATCH_CANCELED");
		}
	}

	@Test
	void tellsTheMemberAboutANewProposal() throws Exception {
		long matchId = open(STARTS_AT);

		long proposalId = propose(member, matchId);

		assertThat(notifications(member)).containsExactly(
				new Row("PROPOSAL_RECEIVED", "새로운 제안이 도착했어요", BODY, matchId, null, proposalId));
		assertThat(notifications(host)).isEmpty();
	}

	@Test
	void tellsTheHostAboutAnAcceptedProposal() throws Exception {
		long matchId = open(STARTS_AT);
		long proposalId = propose(member, matchId);

		perform(member, "/api/v1/proposals/" + proposalId + "/accept", "");

		assertThat(notifications(host)).containsExactly(
				new Row("PROPOSAL_ACCEPTED", "테니스초보님이 제안을 수락했어요", BODY, matchId, null, proposalId));
		assertThat(types(member)).containsExactly("PROPOSAL_RECEIVED");
	}

	@Test
	void doesNotTellTheOtherHostAboutAnApplicationCanceledByAccepting() throws Exception {
		long proposalId = propose(member, open(STARTS_AT));
		apply(member, open(STARTS_AT));

		perform(member, "/api/v1/proposals/" + proposalId + "/accept", "");

		assertThat(types(host)).containsExactlyInAnyOrder("APPLICATION_RECEIVED", "PROPOSAL_ACCEPTED");
		assertThat(types(member)).containsExactly("PROPOSAL_RECEIVED");
	}

	@Test
	void tellsTheHostAboutARejectedProposalAndRemovesItWhenTheRejectionIsUndone() throws Exception {
		long matchId = open(STARTS_AT);
		long proposalId = propose(member, matchId);
		var rejected = new Row("PROPOSAL_REJECTED", "테니스초보님이 제안을 거절했어요", BODY, matchId, null, proposalId);

		perform(member, "/api/v1/proposals/" + proposalId + "/reject", "");
		assertThat(notifications(host)).containsExactly(rejected);

		perform(member, "/api/v1/proposals/" + proposalId + "/cancel-rejection", "");
		assertThat(notifications(host)).isEmpty();
		assertThat(types(member)).containsExactly("PROPOSAL_RECEIVED");

		perform(member, "/api/v1/proposals/" + proposalId + "/reject", "");
		assertThat(notifications(host)).containsExactly(rejected);
	}

	@Test
	void writesTheMatchTimeInSeoul() throws Exception {
		apply(member, open(Instant.parse("2026-12-31T15:00:00Z")));

		assertThat(notifications(host)).singleElement()
				.satisfies(row -> assertThat(row.body()).isEqualTo("1.1(금) 0시 · 장충 테니스장"));
	}

	private record Row(String type, String title, String body, Long matchId, Long applicationId, Long proposalId) {
	}

	private List<Row> notifications(User recipient) {
		entityManager.flush();
		return jdbc.query("select * from notification where recipient_user_id = ? order by id",
				(row, index) -> new Row(row.getString("type"), row.getString("title"), row.getString("body"),
						row.getObject("match_id", Long.class), row.getObject("match_application_id", Long.class),
						row.getObject("match_proposal_id", Long.class)), recipient.getId());
	}

	private List<String> types(User recipient) {
		return notifications(recipient).stream().map(Row::type).toList();
	}

	private long apply(User applicant, long matchId) throws Exception {
		return id(perform(applicant, "/api/v1/matches/" + matchId + "/applications", "{\"refundPolicyAgreed\":true}"),
				"$.result.applicationId");
	}

	private void decide(long matchId, long applicationId, String decision) throws Exception {
		perform(host, "/api/v1/host/matches/" + matchId + "/applications/" + applicationId + "/" + decision, "");
	}

	private void confirmParticipant(long matchId, long applicationId) throws Exception {
		decide(matchId, applicationId, "accept");
		payments.confirm(host.getId(), "127.0.0.1", applicationId);
	}

	private void cancelApplication(long applicationId) throws Exception {
		cancelApplication(member, applicationId);
	}

	private void cancelApplication(User applicant, long applicationId) throws Exception {
		perform(applicant, "/api/v1/applications/" + applicationId + "/cancel", "");
	}

	private long propose(User recipient, long matchId) throws Exception {
		return id(perform(host, "/api/v1/proposals",
				"{\"recipientUserId\":%d,\"matchId\":%d}".formatted(recipient.getId(), matchId)), "$.result.proposalId");
	}

	private String perform(User user, String path, String body) throws Exception {
		entityManager.flush();
		entityManager.clear();
		return mvc.perform(post(path)
						.header("Authorization", "Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken())
						.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String response, String path) {
		return ((Number) JsonPath.read(response, path)).longValue();
	}

	private long open(Instant startsAt) {
		var slot = EntityFixtures.courtSlot(court, host, UUID.randomUUID().toString().substring(0, 8), startsAt);
		entityManager.persist(slot);
		var match = Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.DOUBLES))
				.maleRecruitCount(2).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(startsAt.minus(Duration.ofHours(2))).build();
		entityManager.persist(match);
		entityManager.flush();
		return match.getId();
	}

	private User member(String nickname, Gender gender) {
		var user = EntityFixtures.user(entityManager, nickname, gender);
		entityManager.persist(user);
		return user;
	}
}
