package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class PastMatchListIntegrationTest extends IntegrationTestSupport {

	private static final String PATH = "/api/v1/users/me/matches/past";

	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@Autowired private AreaRepository areas;
	@Autowired private TokenSessionService sessions;
	@Autowired private Clock clock;

	private Instant now;
	private User me;
	private Court court;

	@BeforeEach
	void setUp() {
		now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
		me = member(Gender.MALE);
		court = court();
	}

	@Test
	void listsCompletedAndCanceledMatchesFromTheLatest() throws Exception {
		long hostedCompleted = open(match(me, now.minus(80, ChronoUnit.HOURS)));
		confirm(hostedCompleted, member(Gender.FEMALE));
		long joinedCompleted = open(match(member(Gender.FEMALE), now.minus(90, ChronoUnit.HOURS)));
		long confirmedId = confirm(joinedCompleted, me);
		changeStatus(joinedCompleted, "CONFIRMED");
		long hostedCanceled = open(match(me, now.minus(100, ChronoUnit.HOURS)));
		cancel(hostedCanceled);
		long leftByMe = open(match(member(Gender.FEMALE), now.plus(48, ChronoUnit.HOURS)));
		long leftId = confirm(leftByMe, me);
		cancelApplication(leftId, "CHANGE_OF_MIND");

		String body = past(me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(4))
				.andExpect(jsonPath("$.result.items[0].result").value("CANCELED"))
				.andExpect(jsonPath("$.result.items[0].hosted").value(false))
				.andExpect(jsonPath("$.result.items[0].applicationId").value(leftId))
				.andExpect(jsonPath("$.result.items[0].match.matchStatus").value("RECRUITING"))
				.andExpect(jsonPath("$.result.items[1].result").value("COMPLETED"))
				.andExpect(jsonPath("$.result.items[1].hosted").value(true))
				.andExpect(jsonPath("$.result.items[1].applicationId").isEmpty())
				.andExpect(jsonPath("$.result.items[1].match.courtName").value("지난 매치 테스트 코트"))
				.andExpect(jsonPath("$.result.items[2].result").value("COMPLETED"))
				.andExpect(jsonPath("$.result.items[2].hosted").value(false))
				.andExpect(jsonPath("$.result.items[2].applicationId").value(confirmedId))
				.andExpect(jsonPath("$.result.items[3].result").value("CANCELED"))
				.andExpect(jsonPath("$.result.items[3].hosted").value(true))
				.andReturn().getResponse().getContentAsString();

		assertThat(JsonPath.<List<Number>>read(body, "$.result.items[*].match.matchId"))
				.extracting(Number::longValue)
				.containsExactly(leftByMe, hostedCompleted, joinedCompleted, hostedCanceled);
		assertThat(matchIds(past(me, "filter", "ALL")))
				.containsExactly(leftByMe, hostedCompleted, joinedCompleted, hostedCanceled);
		assertThat(matchIds(past(me, "filter", "COMPLETED"))).containsExactly(hostedCompleted, joinedCompleted);
		assertThat(matchIds(past(me, "filter", "CANCELED"))).containsExactly(leftByMe, hostedCanceled);
		assertThat(matchIds(past(me, "filter", "HOSTED"))).containsExactly(hostedCompleted, hostedCanceled);
		past(me, "filter", "HOSTED").andExpect(jsonPath("$.result.totalElements").value(2));
	}

	@Test
	void completesMatchesOnlyAfterSeventyTwoHoursWithConfirmedParticipants() throws Exception {
		long justConfirmed = open(match(me, now.minus(72, ChronoUnit.HOURS)));
		confirm(justConfirmed, member(Gender.FEMALE));
		long notYet = open(match(me, now.minus(72, ChronoUnit.HOURS).plus(1, ChronoUnit.MINUTES)));
		confirm(notYet, member(Gender.FEMALE));
		long noParticipant = open(match(me, now.minus(80, ChronoUnit.HOURS)));
		apply(noParticipant, member(Gender.FEMALE));
		long rejectedForMe = open(match(member(Gender.FEMALE), now.minus(80, ChronoUnit.HOURS)));
		confirm(rejectedForMe, member(Gender.FEMALE));
		reject(apply(rejectedForMe, me));
		long notMine = open(match(member(Gender.FEMALE), now.minus(80, ChronoUnit.HOURS)));
		confirm(notMine, member(Gender.MALE));

		assertThat(matchIds(past(me))).containsExactly(justConfirmed);
	}

	@Test
	void listsCanceledMatchesOnlyForThoseWhoReportedOrConfirmedPayment() throws Exception {
		User host = member(Gender.FEMALE);
		long confirmedThenCanceled = open(match(host, now.plus(10, ChronoUnit.HOURS)));
		cancelApplication(confirm(confirmedThenCanceled, me), "MATCH_CANCELED");
		cancel(confirmedThenCanceled);
		long reportedThenCanceled = open(match(host, now.plus(9, ChronoUnit.HOURS)));
		cancelApplication(report(reportedThenCanceled, me), "MATCH_CANCELED");
		cancel(reportedThenCanceled);
		long pendingThenCanceled = open(match(host, now.plus(8, ChronoUnit.HOURS)));
		cancelApplication(apply(pendingThenCanceled, me), "MATCH_CANCELED");
		cancel(pendingThenCanceled);
		long reportedThenLeft = open(match(host, now.plus(7, ChronoUnit.HOURS)));
		cancelApplication(report(reportedThenLeft, me), "OTHER");
		long pendingThenLeft = open(match(host, now.plus(6, ChronoUnit.HOURS)));
		cancelApplication(apply(pendingThenLeft, me), "OTHER");

		assertThat(matchIds(past(me))).containsExactly(confirmedThenCanceled, reportedThenCanceled);
	}

	@Test
	void listsAMatchOnceWhenIAppliedAgainAfterCanceling() throws Exception {
		User host = member(Gender.FEMALE);
		long ongoing = open(match(host, now.plus(10, ChronoUnit.HOURS)));
		cancelApplication(confirm(ongoing, me), "OTHER");
		apply(ongoing, me);
		long played = open(match(host, now.minus(80, ChronoUnit.HOURS)));
		cancelApplication(confirm(played, me), "OTHER");
		long playedId = confirm(played, me);
		long leftTwice = open(match(host, now.minus(90, ChronoUnit.HOURS)));
		cancelApplication(confirm(leftTwice, me), "OTHER");
		long lastLeftId = confirm(leftTwice, me);
		cancelApplication(lastLeftId, "OTHER");

		assertThat(matchIds(past(me))).containsExactly(played, leftTwice);
		assertThat(matchIds(past(me, "filter", "COMPLETED"))).containsExactly(played);
		assertThat(matchIds(past(me, "filter", "CANCELED"))).containsExactly(leftTwice);
		past(me).andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.items[0].result").value("COMPLETED"))
				.andExpect(jsonPath("$.result.items[0].applicationId").value(playedId))
				.andExpect(jsonPath("$.result.items[1].result").value("CANCELED"))
				.andExpect(jsonPath("$.result.items[1].applicationId").value(lastLeftId));
	}

	@Test
	void countsReportedParticipantsOfAMatchStillRecruitingAfterILeft() throws Exception {
		long leftByMe = open(match(member(Gender.FEMALE), now.plus(48, ChronoUnit.HOURS)));
		cancelApplication(confirm(leftByMe, me), "OTHER");
		report(leftByMe, member(Gender.MALE));

		past(me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].match.matchId").value(leftByMe))
				.andExpect(jsonPath("$.result.items[0].match.matchStatus").value("RECRUITING"))
				.andExpect(jsonPath("$.result.items[0].match.currentParticipantCount").value(2));
	}

	@Test
	void pagesThroughPastMatchesAndRejectsPagesOutOfRange() throws Exception {
		past(me).andExpect(status().isOk()).andExpect(jsonPath("$.result.items").isEmpty())
				.andExpect(jsonPath("$.result.totalElements").value(0));
		long older = open(match(me, now.minus(90, ChronoUnit.HOURS)));
		confirm(older, member(Gender.FEMALE));
		long newer = open(match(me, now.minus(80, ChronoUnit.HOURS)));
		confirm(newer, member(Gender.FEMALE));

		past(me, "size", "1").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].match.matchId").value(newer))
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.hasNext").value(true));
		past(me, "size", "1", "page", "1").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].match.matchId").value(older))
				.andExpect(jsonPath("$.result.hasNext").value(false));
		past(me, "size", "1", "page", "2").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MATCH_PAGE_OUT_OF_RANGE"));
	}

	@ParameterizedTest
	@CsvSource({"size, 0", "size, 51", "page, -1", "page, 10001", "filter, PENDING"})
	void rejectsInvalidValues(String name, String value) throws Exception {
		past(me, name, value).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
	}

	@Test
	void requiresAuthentication() throws Exception {
		mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
	}

	@Test
	void runsTheSameNumberOfQueriesRegardlessOfTheNumberOfMatches() throws Exception {
		confirm(open(match(me, now.minus(80, ChronoUnit.HOURS))), member(Gender.FEMALE));
		String auth = bearer(me);
		long single = countQueries(auth, 1);

		confirm(open(match(member(Gender.FEMALE), now.minus(81, ChronoUnit.HOURS))), me);
		cancel(open(match(me, now.minus(82, ChronoUnit.HOURS))));

		assertThat(countQueries(auth, 3)).isEqualTo(single);
	}

	private long countQueries(String auth, int expectedItems) throws Exception {
		entityManager.flush();
		entityManager.clear();
		var statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		try {
			statistics.clear();
			mvc.perform(get(PATH).header("Authorization", auth)).andExpect(status().isOk())
					.andExpect(jsonPath("$.result.items.length()").value(expectedItems));
			return statistics.getPrepareStatementCount();
		} finally {
			statistics.setStatisticsEnabled(false);
		}
	}

	private ResultActions past(User user, String... params) throws Exception {
		var request = get(PATH).header("Authorization", bearer(user));
		for (int i = 0; i < params.length; i += 2) {
			request.param(params[i], params[i + 1]);
		}
		return mvc.perform(request);
	}

	private List<Long> matchIds(ResultActions result) throws Exception {
		String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return JsonPath.<List<Number>>read(body, "$.result.items[*].match.matchId").stream()
				.map(Number::longValue).toList();
	}

	private Match.MatchBuilder match(User host, Instant endsAt) {
		Instant startsAt = endsAt.minus(2, ChronoUnit.HOURS);
		var slot = EntityFixtures.courtSlot(court, host, UUID.randomUUID().toString().substring(0, 8), startsAt);
		entityManager.persist(slot);
		return Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.SINGLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(startsAt.minus(2, ChronoUnit.HOURS));
	}

	private long open(Match.MatchBuilder builder) {
		var match = builder.build();
		entityManager.persist(match);
		entityManager.flush();
		return match.getId();
	}

	private long apply(long matchId, User applicant) {
		MatchApplication application = EntityFixtures.matchApplication(entityManager.find(Match.class, matchId),
				applicant);
		entityManager.persist(application);
		entityManager.flush();
		return application.getId();
	}

	private long report(long matchId, User participant) {
		long applicationId = apply(matchId, participant);
		jdbc.update("update match_application set status = 'PAYMENT_REPORTED', payment_reported_at = ? where id = ?",
				Timestamp.from(now), applicationId);
		return applicationId;
	}

	private long confirm(long matchId, User participant) {
		long applicationId = apply(matchId, participant);
		jdbc.update("update match_application set status = 'CONFIRMED', payment_confirmed_at = ? where id = ?",
				Timestamp.from(now), applicationId);
		return applicationId;
	}

	private void cancelApplication(long applicationId, String reason) {
		jdbc.update("""
				update match_application set status = 'CANCELED', cancel_reason = ?, canceled_at = ?, closed_at = ?
				where id = ?
				""", reason, Timestamp.from(now), Timestamp.from(now), applicationId);
	}

	private void reject(long applicationId) {
		jdbc.update("update match_application set status = 'REJECTED', closed_at = ? where id = ?",
				Timestamp.from(now), applicationId);
	}

	private void changeStatus(long matchId, String status) {
		jdbc.update("update match set status = ? where id = ?", status, matchId);
	}

	private void cancel(long matchId) {
		jdbc.update("update match set status = 'CANCELED', cancel_reason = 'WEATHER', canceled_at = ? where id = ?",
				Timestamp.from(now), matchId);
	}

	private Court court() {
		var court = Court.builder().area(areas.findByCode("11440").orElseThrow())
				.name("지난 매치 테스트 코트").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		return court;
	}

	private User member(Gender gender) {
		var user = EntityFixtures.user(entityManager, "지난" + UUID.randomUUID().toString().substring(0, 8), gender);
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
