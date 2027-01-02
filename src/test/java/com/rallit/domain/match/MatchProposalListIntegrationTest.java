package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.hamcrest.Matcher;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class MatchProposalListIntegrationTest extends IntegrationTestSupport {

	private static final String RECEIVED = "/api/v1/users/me/proposals/received";
	private static final String SENT = "/api/v1/users/me/proposals/sent";

	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@Autowired private AreaRepository areas;
	@Autowired private TokenSessionService sessions;
	@MockitoBean private Clock clock;

	private final AtomicReference<Instant> now = new AtomicReference<>();
	private Instant startsAt;
	private User host;
	private User recipient;

	@BeforeEach
	void setUp() {
		now.set(Instant.now().truncatedTo(ChronoUnit.HOURS));
		when(clock.instant()).thenAnswer(call -> now.get());
		startsAt = now.get().plus(5, ChronoUnit.DAYS);
		host = member(Gender.MALE);
		recipient = member(Gender.FEMALE);
	}

	@Test
	void showsWhoProposedWhichMatchWithItsParticipants() throws Exception {
		jdbc.update("update users set profile_image_key = 'profiles/host' where id = ?", host.getId());
		long matchId = open(match().maleRecruitCount(2).ranked(true));
		participate(matchId, "PAYMENT_PENDING");
		participate(matchId, "PENDING");
		var confirmed = participate(matchId, "CONFIRMED");
		long proposalId = propose(matchId, recipient, "캔볼 포함입니다", hours(24));

		list(recipient, RECEIVED).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(1))
				.andExpect(jsonPath("$.result.items[0].proposalId").value(proposalId))
				.andExpect(jsonPath("$.result.items[0].proposalStatus").value("PENDING"))
				.andExpect(jsonPath("$.result.items[0].message").value("캔볼 포함입니다"))
				.andExpect(jsonPath("$.result.items[0].replyDueAt").value(hours(24).toString()))
				.andExpect(jsonPath("$.result.items[0].match.ranked").value(true))
				.andExpect(jsonPath("$.result.items[0].proposer.userId").value(host.getId()))
				.andExpect(jsonPath("$.result.items[0].proposer.nickname").value(host.getNickname()))
				.andExpect(jsonPath("$.result.items[0].proposer.profileImageUrl")
						.value("/api/v1/users/" + host.getId() + "/profile-image"))
				.andExpect(jsonPath("$.result.items[0].proposer.gender").value("MALE"))
				.andExpect(jsonPath("$.result.items[0].proposer.ntrp").isNumber())
				.andExpect(jsonPath("$.result.items[0].proposer.ageGroup").isString())
				.andExpect(jsonPath("$.result.items[0].proposer.experienceYears").isNumber())
				.andExpect(jsonPath("$.result.items[0].match.matchId").value(matchId))
				.andExpect(jsonPath("$.result.items[0].match.matchTypes", contains("SINGLES")))
				.andExpect(jsonPath("$.result.items[0].match.startsAt").value(startsAt.toString()))
				.andExpect(jsonPath("$.result.items[0].match.courtName").value("제안 목록 테스트 코트"))
				.andExpect(jsonPath("$.result.items[0].match.participationFee").value(10000))
				.andExpect(jsonPath("$.result.items[0].match.paymentAmount").value(11000))
				.andExpect(jsonPath("$.result.items[0].match.currentParticipantCount").value(2))
				.andExpect(jsonPath("$.result.items[0].match.capacity").value(4))
				.andExpect(jsonPath("$.result.items[0].participants[*].userId",
						contains(host.getId().intValue(), confirmed.getId().intValue())))
				.andExpect(jsonPath("$.result.items[0].participants[0].profileImageUrl")
						.value("/api/v1/users/" + host.getId() + "/profile-image"))
				.andExpect(jsonPath("$.result.items[0].participants[1].profileImageUrl").value(nullValue()));
	}

	@Test
	void putsWaitingProposalsFirstByDeadlineAndClosedOnesBelowByLatest() throws Exception {
		long rejectedEarlier = propose(open(match()), recipient, null, hours(20));
		respond(rejectedEarlier, "REJECTED", hours(-5));
		long later = propose(open(match()), recipient, null, hours(20));
		long expired = propose(open(match()), recipient, null, hours(-3));
		long sooner = propose(open(match()), recipient, null, hours(2));
		long acceptedLatest = propose(open(match()), recipient, null, hours(1));
		respond(acceptedLatest, "ACCEPTED", hours(-1));

		list(recipient, RECEIVED)
				.andExpect(jsonPath("$.result.items[*].proposalId", ids(sooner, later, acceptedLatest, expired, rejectedEarlier)))
				.andExpect(jsonPath("$.result.items[*].proposalStatus",
						contains("PENDING", "PENDING", "ACCEPTED", "EXPIRED", "REJECTED")))
				.andExpect(jsonPath("$.result.items[0].message").value(nullValue()));
	}

	@Test
	void keepsOldReceivedProposals() throws Exception {
		long rejected = propose(open(match()), recipient, null, hours(1));
		respond(rejected, "REJECTED", now.get());
		now.updateAndGet(time -> time.plus(30, ChronoUnit.DAYS));

		list(recipient, RECEIVED).andExpect(jsonPath("$.result.items[*].proposalId", ids(rejected)));
	}

	@ParameterizedTest
	@ValueSource(strings = {RECEIVED, SENT})
	void showsAProposalAsExpiredFromItsDeadline(String path) throws Exception {
		propose(open(match()), recipient, null, hours(24));
		var viewer = path.equals(RECEIVED) ? recipient : host;

		now.updateAndGet(time -> time.plus(24, ChronoUnit.HOURS).minusMillis(1));
		list(viewer, path).andExpect(jsonPath("$.result.items[0].proposalStatus").value("PENDING"));
		now.updateAndGet(time -> time.plusMillis(1));
		list(viewer, path).andExpect(jsonPath("$.result.items[0].proposalStatus").value("EXPIRED"));
	}

	@Test
	void showsWhomIProposedToFromTheLatest() throws Exception {
		long matchId = open(match().ranked(true));
		long first = propose(matchId, recipient, "첫 제안", hours(1));
		var another = member(Gender.FEMALE);
		long second = propose(matchId, another, null, hours(24));
		propose(open(match(member(Gender.MALE))), recipient, null, hours(24));

		list(host, SENT).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.items[*].proposalId", ids(second, first)))
				.andExpect(jsonPath("$.result.items[0].recipient.userId").value(another.getId()))
				.andExpect(jsonPath("$.result.items[1].recipient.userId").value(recipient.getId()))
				.andExpect(jsonPath("$.result.items[1].recipient.nickname").value(recipient.getNickname()))
				.andExpect(jsonPath("$.result.items[1].message").value("첫 제안"))
				.andExpect(jsonPath("$.result.items[1].replyDueAt").value(hours(1).toString()))
				.andExpect(jsonPath("$.result.items[1].match.matchId").value(matchId))
				.andExpect(jsonPath("$.result.items[1].match.currentParticipantCount").value(1))
				.andExpect(jsonPath("$.result.items[1].match.ranked").value(true));
		list(recipient, SENT).andExpect(jsonPath("$.result.totalElements").value(0));
		list(host, RECEIVED).andExpect(jsonPath("$.result.totalElements").value(0));
	}

	@ParameterizedTest
	@CsvSource({"PENDING, false", "EXPIRED, false", "REJECTED, false", "ACCEPTED, true"})
	void hidesRejectedAndExpiredSentProposalsAfterSevenDays(String status, boolean kept) throws Exception {
		Instant closedAt = now.get();
		long proposalId = propose(open(match()), recipient, null, status.equals("REJECTED") ? hours(20) : closedAt);
		respond(proposalId, status, status.equals("PENDING") || status.equals("EXPIRED") ? null : closedAt);

		now.set(closedAt.plus(7, ChronoUnit.DAYS).minusMillis(1));
		list(host, SENT).andExpect(jsonPath("$.result.totalElements").value(1));
		now.set(closedAt.plus(7, ChronoUnit.DAYS));
		list(host, SENT).andExpect(jsonPath("$.result.totalElements").value(kept ? 1 : 0))
				.andExpect(jsonPath("$.result.items.length()").value(kept ? 1 : 0));
	}

	@ParameterizedTest
	@ValueSource(strings = {RECEIVED, SENT})
	void pagesTheList(String path) throws Exception {
		var viewer = path.equals(RECEIVED) ? recipient : host;
		for (int i = 1; i <= 7; i++) {
			propose(open(match()), recipient, null, hours(i));
		}

		list(viewer, path, "size", "6").andExpect(jsonPath("$.result.items.length()").value(6))
				.andExpect(jsonPath("$.result.hasNext").value(true))
				.andExpect(jsonPath("$.result.totalElements").value(7));
		list(viewer, path, "size", "6", "page", "1").andExpect(jsonPath("$.result.items.length()").value(1))
				.andExpect(jsonPath("$.result.hasNext").value(false));
		list(viewer, path, "size", "6", "page", "2").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items").isEmpty());
		for (String[] invalid : new String[][] {{"page", "-1"}, {"size", "0"}, {"size", "51"}}) {
			list(viewer, path, invalid).andExpect(status().isBadRequest());
		}
		mvc.perform(get(path)).andExpect(status().isUnauthorized());
	}

	@ParameterizedTest
	@ValueSource(strings = {RECEIVED, SENT})
	void usesTheSameNumberOfQueriesForMoreProposals(String path) throws Exception {
		for (int i = 0; i < 2; i++) {
			long matchId = open(match());
			participate(matchId, "CONFIRMED");
			propose(matchId, recipient, null, hours(24));
		}
		String auth = bearer(path.equals(RECEIVED) ? recipient : host);
		long two = countQueries(auth, path, 2);

		for (int i = 0; i < 3; i++) {
			var opener = path.equals(RECEIVED) ? member(Gender.MALE) : host;
			long matchId = open(match(opener));
			participate(matchId, "CONFIRMED");
			propose(matchId, path.equals(RECEIVED) ? recipient : member(Gender.FEMALE), null, hours(24));
		}

		assertThat(countQueries(auth, path, 5)).isEqualTo(two);
	}

	private long countQueries(String auth, String path, int expectedItems) throws Exception {
		entityManager.flush();
		entityManager.clear();
		var statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		try {
			statistics.clear();
			mvc.perform(get(path).header("Authorization", auth)).andExpect(status().isOk())
					.andExpect(jsonPath("$.result.items.length()").value(expectedItems));
			return statistics.getPrepareStatementCount();
		} finally {
			statistics.setStatisticsEnabled(false);
		}
	}

	private static Matcher<Iterable<? extends Integer>> ids(long... proposalIds) {
		return contains(Arrays.stream(proposalIds).mapToObj(id -> (int) id).toArray(Integer[]::new));
	}

	private Instant hours(int amount) {
		return now.get().plus(amount, ChronoUnit.HOURS);
	}

	private long propose(long matchId, User to, String message, Instant replyDueAt) {
		var proposal = MatchProposal.create(entityManager.getReference(Match.class, matchId),
				entityManager.getReference(User.class, to.getId()), message, replyDueAt);
		entityManager.persist(proposal);
		entityManager.flush();
		return proposal.getId();
	}

	private void respond(long proposalId, String status, Instant respondedAt) {
		jdbc.update("update match_proposal set status = ?, responded_at = ? where id = ?", status,
				respondedAt == null ? null : Timestamp.from(respondedAt), proposalId);
	}

	private User participate(long matchId, String status) {
		var participant = member(Gender.MALE);
		var application = EntityFixtures.matchApplication(entityManager.find(Match.class, matchId), participant);
		entityManager.persist(application);
		entityManager.flush();
		jdbc.update("update match_application set status = ? where id = ?", status, application.getId());
		return participant;
	}

	private ResultActions list(User viewer, String path, String... params) throws Exception {
		var request = get(path).header("Authorization", bearer(viewer));
		for (int i = 0; i < params.length; i += 2) {
			request.param(params[i], params[i + 1]);
		}
		return mvc.perform(request);
	}

	private Match.MatchBuilder match() {
		return match(host);
	}

	private Match.MatchBuilder match(User opener) {
		var court = Court.builder().area(areas.findByCode("11440").orElseThrow()).name("제안 목록 테스트 코트")
				.address("서울특별시").latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		var slot = EntityFixtures.courtSlot(court, opener, UUID.randomUUID().toString().substring(0, 8), startsAt);
		entityManager.persist(slot);
		return Match.builder().courtSlot(slot).host(opener).matchTypes(Set.of(MatchType.SINGLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(startsAt.minus(Duration.ofHours(2)));
	}

	private long open(Match.MatchBuilder builder) {
		var match = builder.build();
		entityManager.persist(match);
		entityManager.flush();
		return match.getId();
	}

	private User member(Gender gender) {
		var user = EntityFixtures.user(entityManager, "목록" + UUID.randomUUID().toString().substring(0, 8), gender);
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
