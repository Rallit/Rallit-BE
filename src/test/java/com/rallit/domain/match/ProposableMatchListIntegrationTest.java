package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
class ProposableMatchListIntegrationTest extends IntegrationTestSupport {

	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@Autowired private TokenSessionService sessions;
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
		court = Court.builder().name("제안할 매치 테스트 코트").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		host = member(Gender.MALE);
		recipient = member(Gender.FEMALE);
	}

	@Test
	void givesTheErrorThatSendingAProposalWouldReturn() throws Exception {
		var expected = new LinkedHashMap<Long, String>();
		expected.put(open(match()), null);
		expected.put(proposed(MatchProposalStatus.PENDING), "PROPOSAL_DUPLICATED");
		expected.put(proposed(MatchProposalStatus.REJECTED), "PROPOSAL_REJECTED");
		expected.put(proposed(MatchProposalStatus.EXPIRED), null);
		expected.put(overdue(MatchProposalStatus.PENDING), null);
		expected.put(overdue(MatchProposalStatus.REJECTED), "PROPOSAL_REJECTED");
		for (var active : MatchApplicationStatus.ACTIVE) {
			expected.put(applied(active), "RECIPIENT_ALREADY_APPLIED");
		}
		for (var closed : MatchApplicationStatus.CLOSED) {
			expected.put(applied(closed), null);
		}
		expected.put(open(match().femaleRecruitCount(0)), "GENDER_NOT_RECRUITED");
		expected.put(open(match().sameGenderOnly(true)), "GENDER_NOT_RECRUITED");
		expected.put(filledBy(Gender.FEMALE), "RECRUITMENT_FULL");
		expected.put(filledBy(Gender.MALE), null);

		assertThat(blockReasons(recipient)).isEqualTo(expected);
		assertThat(errorsOfSendingAProposal(expected.keySet())).isEqualTo(expected);
	}

	@Test
	void givesTheFirstReasonInTheOrderOfSendingAProposal() throws Exception {
		var expected = new LinkedHashMap<Long, String>();
		long notRecruited = proposed(MatchProposalStatus.PENDING);
		jdbc.update("update match set female_recruit_count = 0 where id = ?", notRecruited);
		expected.put(notRecruited, "GENDER_NOT_RECRUITED");
		long appliedAndFull = applied(MatchApplicationStatus.PENDING);
		apply(appliedAndFull, member(Gender.FEMALE), MatchApplicationStatus.CONFIRMED);
		expected.put(appliedAndFull, "RECIPIENT_ALREADY_APPLIED");
		long appliedAndProposed = applied(MatchApplicationStatus.PENDING);
		propose(appliedAndProposed, recipient, MatchProposalStatus.PENDING);
		expected.put(appliedAndProposed, "RECIPIENT_ALREADY_APPLIED");
		long fullAndRejected = filledBy(Gender.FEMALE);
		propose(fullAndRejected, recipient, MatchProposalStatus.REJECTED);
		expected.put(fullAndRejected, "RECRUITMENT_FULL");

		assertThat(blockReasons(recipient)).isEqualTo(expected);
		assertThat(errorsOfSendingAProposal(expected.keySet())).isEqualTo(expected);
	}

	@Test
	void blocksAMemberWhoAcceptedUntilTheyLeave() throws Exception {
		long matchId = proposed(MatchProposalStatus.ACCEPTED);
		apply(matchId, recipient, MatchApplicationStatus.PAYMENT_PENDING);
		assertThat(blockReasons(recipient)).containsEntry(matchId, "RECIPIENT_ALREADY_APPLIED");

		jdbc.update("update match_application set status = 'CANCELED', closed_at = ? where match_id = ?",
				Timestamp.from(now.get()), matchId);

		assertThat(blockReasons(recipient)).containsEntry(matchId, null);
		send(matchId, recipient).andExpect(status().isCreated());
		assertThat(blockReasons(recipient)).containsEntry(matchId, "PROPOSAL_DUPLICATED");
	}

	@Test
	void allowsAnotherProposalFromTheMomentTheReplyDeadlinePasses() throws Exception {
		long matchId = open(match());
		send(matchId, recipient).andExpect(status().isCreated());

		now.updateAndGet(time -> time.plus(24, ChronoUnit.HOURS).minusMillis(1));
		assertThat(blockReasons(recipient)).containsEntry(matchId, "PROPOSAL_DUPLICATED");
		now.updateAndGet(time -> time.plusMillis(1));
		assertThat(blockReasons(recipient)).containsEntry(matchId, null);
	}

	@Test
	void ignoresProposalsAndApplicationsOfOtherMembers() throws Exception {
		var other = member(Gender.FEMALE);
		long matchId = open(match());
		propose(matchId, other, MatchProposalStatus.REJECTED);
		apply(matchId, member(Gender.FEMALE), MatchApplicationStatus.PAYMENT_REPORTED);

		assertThat(blockReasons(recipient)).containsEntry(matchId, null);
		assertThat(blockReasons(other)).containsEntry(matchId, "PROPOSAL_REJECTED");
	}

	@Test
	void blocksEveryMatchForAMemberWhoDoesNotAcceptProposals() throws Exception {
		var matchIds = List.of(open(match()), proposed(MatchProposalStatus.PENDING), open(match().femaleRecruitCount(0)));
		jdbc.update("update users set proposal_enabled = false where id = ?", recipient.getId());

		var expected = new LinkedHashMap<Long, String>();
		matchIds.forEach(matchId -> expected.put(matchId, "RECIPIENT_NOT_ACCEPTING_PROPOSALS"));
		assertThat(blockReasons(recipient)).isEqualTo(expected);
		assertThat(errorsOfSendingAProposal(matchIds)).isEqualTo(expected);
	}

	@Test
	void rejectsRecipientsLikeSendingAProposal() throws Exception {
		var onboarding = onboardingMember();

		for (int attempt = 0; attempt < 2; attempt++) {
			list("recipientUserId", host.getId().toString()).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("PROPOSAL_TO_SELF"));
			for (Long missing : List.of(onboarding.getId(), Long.MAX_VALUE)) {
				list("recipientUserId", missing.toString()).andExpect(status().isNotFound())
						.andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
			}
			open(match());
		}
	}

	@Test
	void hidesWhetherARecipientExistsFromMembersWhoHaveNotOnboarded() throws Exception {
		var requester = onboardingMember();
		var recipientIds = List.of(recipient.getId(), onboardingMember().getId(), Long.MAX_VALUE, requester.getId());

		for (Long recipientId : recipientIds) {
			for (var result : List.of(listAs(requester, "recipientUserId", recipientId.toString()),
					sendAs(requester, Long.MAX_VALUE, recipientId))) {
				result.andExpect(status().isForbidden())
						.andExpect(jsonPath("$.code").value("MATCH_ONBOARDING_REQUIRED"))
						.andExpect(jsonPath("$.message").value("온보딩을 완료해야 경기를 제안할 수 있습니다."));
			}
		}
	}

	@Test
	void checksTheInputBeforeOnboarding() throws Exception {
		var requester = onboardingMember();

		listAs(requester, "recipientUserId", recipient.getId().toString(), "statuses", "RECRUITING")
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
		listAs(requester, "recipientUserId", "0")
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
	}

	@Test
	void doesNotRequireOnboardingWithoutARecipient() throws Exception {
		var requester = onboardingMember();

		assertThat(items(listAs(requester))).isEmpty();
		assertThat(items(listAs(requester, "recipientUserId", ""))).isEmpty();
		assertThat(items(listAs(requester, "statuses", "RECRUITING"))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"0", "-1", "abc"})
	void rejectsInvalidRecipientIds(String recipientUserId) throws Exception {
		list("recipientUserId", recipientUserId).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
	}

	@Test
	void doesNotCombineTheRecipientWithStatuses() throws Exception {
		long matchId = open(match());
		String recipientId = recipient.getId().toString();

		list("recipientUserId", recipientId, "statuses", "RECRUITING").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
		list("recipientUserId", recipientId, "statuses", "").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].matchId").value(matchId));
	}

	@Test
	void addsTheReasonAfterTheExistingFieldsOnlyWhenARecipientIsGiven() throws Exception {
		long matchId = open(match());

		var plain = items(list()).getFirst();
		assertThat(plain).containsEntry("matchId", (int) matchId).doesNotContainKey("proposalBlockReason");
		assertThat(items(list("recipientUserId", ""))).containsExactly(plain);
		assertThat(items(list("statuses", "RECRUITING"))).containsExactly(plain);
		assertThat(items(request("/api/v1/users/" + host.getId() + "/hosted-matches"))).containsExactly(plain);
		assertThat(items(request("/api/v1/matches"))).contains(plain);

		var expected = new LinkedHashMap<>(plain);
		expected.put("proposalBlockReason", null);
		var item = items(list("recipientUserId", recipient.getId().toString())).getFirst();
		assertThat(item).isEqualTo(expected);
		assertThat(item.keySet()).containsExactlyElementsOf(expected.keySet());
	}

	@Test
	void pagesThroughProposableMatches() throws Exception {
		open(match());
		long second = proposed(MatchProposalStatus.PENDING);
		String recipientId = recipient.getId().toString();

		list("recipientUserId", recipientId, "size", "1", "page", "1").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items.length()").value(1))
				.andExpect(jsonPath("$.result.items[0].matchId").value(second))
				.andExpect(jsonPath("$.result.items[0].proposalBlockReason").value("PROPOSAL_DUPLICATED"))
				.andExpect(jsonPath("$.result.totalElements").value(2));
		list("recipientUserId", recipientId, "size", "1", "page", "2").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MATCH_PAGE_OUT_OF_RANGE"));
	}

	@Test
	void returnsAnEmptyPageWhenIHaveNoRecruitingMatch() throws Exception {
		assertThat(blockReasons(recipient)).isEmpty();
	}

	@Test
	void runsTheSameNumberOfQueriesRegardlessOfTheNumberOfMatches() throws Exception {
		proposed(MatchProposalStatus.PENDING);
		long one = countQueries(1);

		proposed(MatchProposalStatus.REJECTED);
		applied(MatchApplicationStatus.CONFIRMED);
		filledBy(Gender.FEMALE);
		open(match());

		assertThat(countQueries(5)).isEqualTo(one);
	}

	private long countQueries(int expectedItems) throws Exception {
		String auth = bearer(host);
		var statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		try {
			statistics.clear();
			mvc.perform(get("/api/v1/host/matches").header("Authorization", auth)
							.param("recipientUserId", recipient.getId().toString())).andExpect(status().isOk())
					.andExpect(jsonPath("$.result.items.length()").value(expectedItems));
			return statistics.getPrepareStatementCount();
		} finally {
			statistics.setStatisticsEnabled(false);
		}
	}

	private Map<Long, String> blockReasons(User to) throws Exception {
		var reasons = new LinkedHashMap<Long, String>();
		for (var item : items(list("recipientUserId", to.getId().toString(), "size", "50"))) {
			assertThat(item).containsKey("proposalBlockReason");
			reasons.put(((Number) item.get("matchId")).longValue(), (String) item.get("proposalBlockReason"));
		}
		return reasons;
	}

	private Map<Long, String> errorsOfSendingAProposal(Collection<Long> matchIds) throws Exception {
		var errors = new LinkedHashMap<Long, String>();
		for (Long matchId : matchIds) {
			String body = send(matchId, recipient).andReturn().getResponse().getContentAsString();
			String code = JsonPath.read(body, "$.code");
			errors.put(matchId, "COMMON201".equals(code) ? null : code);
		}
		return errors;
	}

	private ResultActions send(long matchId, User to) throws Exception {
		return sendAs(host, matchId, to.getId());
	}

	private ResultActions sendAs(User from, long matchId, Long recipientId) throws Exception {
		return mvc.perform(post("/api/v1/proposals").header("Authorization", bearer(from))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"recipientUserId\": %d, \"matchId\": %d}".formatted(recipientId, matchId)));
	}

	private ResultActions list(String... params) throws Exception {
		return listAs(host, params);
	}

	private ResultActions listAs(User user, String... params) throws Exception {
		return requestAs(user, "/api/v1/host/matches", params);
	}

	private ResultActions request(String path, String... params) throws Exception {
		return requestAs(host, path, params);
	}

	private ResultActions requestAs(User user, String path, String... params) throws Exception {
		var request = get(path).header("Authorization", bearer(user));
		for (int i = 0; i < params.length; i += 2) {
			request.param(params[i], params[i + 1]);
		}
		return mvc.perform(request);
	}

	private static List<Map<String, Object>> items(ResultActions result) throws Exception {
		return JsonPath.read(result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
				"$.result.items");
	}

	private long proposed(MatchProposalStatus status) {
		long matchId = open(match());
		propose(matchId, recipient, status);
		return matchId;
	}

	private long overdue(MatchProposalStatus status) {
		long matchId = proposed(status);
		jdbc.update("update match_proposal set reply_due_at = ? where match_id = ?", Timestamp.from(now.get()), matchId);
		return matchId;
	}

	private void propose(long matchId, User to, MatchProposalStatus status) {
		var proposal = MatchProposal.create(entityManager.getReference(Match.class, matchId),
				entityManager.getReference(User.class, to.getId()), null, now.get().plus(Duration.ofDays(1)));
		entityManager.persist(proposal);
		entityManager.flush();
		jdbc.update("update match_proposal set status = ? where id = ?", status.name(), proposal.getId());
	}

	private long applied(MatchApplicationStatus status) {
		long matchId = open(match());
		apply(matchId, recipient, status);
		return matchId;
	}

	private long filledBy(Gender gender) {
		long matchId = open(match());
		apply(matchId, member(gender), MatchApplicationStatus.CONFIRMED);
		return matchId;
	}

	private void apply(long matchId, User applicant, MatchApplicationStatus status) {
		var application = MatchApplication.create(entityManager.getReference(Match.class, matchId),
				entityManager.find(User.class, applicant.getId()), now.get(), now.get().plus(Duration.ofDays(1)));
		entityManager.persist(application);
		entityManager.flush();
		jdbc.update("update match_application set status = ?, closed_at = ? where id = ?", status.name(),
				MatchApplicationStatus.CLOSED.contains(status) ? Timestamp.from(now.get()) : null, application.getId());
	}

	private Match.MatchBuilder match() {
		var slot = EntityFixtures.courtSlot(court, host, UUID.randomUUID().toString().substring(0, 8), startsAt);
		entityManager.persist(slot);
		return Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.SINGLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(startsAt.minus(Duration.ofHours(1)));
	}

	private long open(Match.MatchBuilder builder) {
		var match = builder.build();
		entityManager.persist(match);
		entityManager.flush();
		return match.getId();
	}

	private User member(Gender gender) {
		var user = EntityFixtures.user(entityManager, "제안" + UUID.randomUUID().toString().substring(0, 8), gender);
		entityManager.persist(user);
		entityManager.flush();
		return user;
	}

	private User onboardingMember() {
		var user = User.signUp();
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
