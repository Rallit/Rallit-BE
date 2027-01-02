package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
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
import org.junit.jupiter.params.provider.ValueSource;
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
class HostedMatchListIntegrationTest extends IntegrationTestSupport {

	private static final String MAPO = "11440";
	private static final String JUNG = "11140";

	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@Autowired private AreaRepository areas;
	@Autowired private TokenSessionService sessions;
	@Autowired private Clock clock;

	private Instant base;
	private User host;

	@BeforeEach
	void setUp() {
		base = clock.instant().truncatedTo(ChronoUnit.HOURS).plus(3, ChronoUnit.DAYS);
		host = member(Gender.MALE);
	}

	@Test
	void listsMyRecruitingMatchesFromTheEarliest() throws Exception {
		var mapo = court(MAPO);
		long latest = open(match(host, mapo, base.plus(5, ChronoUnit.HOURS)));
		long middle = open(match(host, mapo, base.plus(1, ChronoUnit.HOURS)));
		long earliest = open(match(host, court(null), base));
		long sameTime = open(match(host, mapo, base.plus(5, ChronoUnit.HOURS)));
		open(match(member(Gender.FEMALE), mapo, base));

		String body = mine(host).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(4))
				.andExpect(jsonPath("$.result.items[0].areaName").value(nullValue()))
				.andReturn().getResponse().getContentAsString();

		assertThat(JsonPath.<List<Number>>read(body, "$.result.items[*].matchId"))
				.extracting(Number::longValue).containsExactly(earliest, middle, latest, sameTime);
	}

	@Test
	void showsTheCardValuesWithTheHostAndOccupiedSeatsCounted() throws Exception {
		var match = match(host, court(JUNG), base).matchTypes(Set.of(MatchType.MIXED_DOUBLES)).femaleRecruitCount(2)
				.minNtrp(new BigDecimal("2.5")).maxNtrp(new BigDecimal("3.5")).ranked(true);
		long matchId = open(match);
		confirm(matchId, member(Gender.FEMALE));
		entityManager.persist(EntityFixtures.matchApplication(
				entityManager.find(Match.class, matchId), member(Gender.FEMALE)));

		mine(host).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].matchId").value(matchId))
				.andExpect(jsonPath("$.result.items[0].matchStatus").value("RECRUITING"))
				.andExpect(jsonPath("$.result.items[0].matchTypes[0]").value("MIXED_DOUBLES"))
				.andExpect(jsonPath("$.result.items[0].startsAt").value(base.toString()))
				.andExpect(jsonPath("$.result.items[0].endsAt").value(base.plus(2, ChronoUnit.HOURS).toString()))
				.andExpect(jsonPath("$.result.items[0].courtName").value("내 매치 테스트 코트"))
				.andExpect(jsonPath("$.result.items[0].areaName").value("중구"))
				.andExpect(jsonPath("$.result.items[0].participationFee").value(10000))
				.andExpect(jsonPath("$.result.items[0].paymentAmount").value(11000))
				.andExpect(jsonPath("$.result.items[0].minNtrp").value(2.5))
				.andExpect(jsonPath("$.result.items[0].maxNtrp").value(3.5))
				.andExpect(jsonPath("$.result.items[0].ranked").value(true))
				.andExpect(jsonPath("$.result.items[0].currentParticipantCount").value(2))
				.andExpect(jsonPath("$.result.items[0].capacity").value(4));
	}

	@Test
	void keepsFullMatchesInBothListsWhileTheyAreStillRecruiting() throws Exception {
		long full = open(match(host, court(MAPO), base));
		confirm(full, member(Gender.MALE));
		confirm(full, member(Gender.FEMALE));

		mine(host).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].matchId").value(full))
				.andExpect(jsonPath("$.result.items[0].currentParticipantCount").value(3))
				.andExpect(jsonPath("$.result.items[0].capacity").value(3));
		hosted(member(Gender.FEMALE), host).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].matchId").value(full));
	}

	@Test
	void excludesClosedAndNotRecruitingMatchesFromBothLists() throws Exception {
		var court = court(MAPO);
		long recruiting = open(match(host, court, base));
		open(match(host, court, base).recruitmentDeadline(clock.instant().minusSeconds(1)));
		open(match(host, court, clock.instant().plus(119, ChronoUnit.MINUTES))
				.recruitmentDeadline(clock.instant().plus(30, ChronoUnit.MINUTES)));
		long confirmed = open(match(host, court, base));
		changeStatus(confirmed, "CONFIRMED");
		cancel(open(match(host, court, base)));

		mine(host).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(1))
				.andExpect(jsonPath("$.result.items[0].matchId").value(recruiting));
		hosted(member(Gender.FEMALE), host).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(1))
				.andExpect(jsonPath("$.result.items[0].matchId").value(recruiting));
	}

	@Test
	void listsClosedAndConfirmedMatchesWhenStatusesAreGiven() throws Exception {
		var court = court(MAPO);
		long finallyClosed = open(match(host, court, clock.instant().plus(119, ChronoUnit.MINUTES))
				.recruitmentDeadline(clock.instant().plus(30, ChronoUnit.MINUTES)));
		long confirmed = open(match(host, court, base));
		changeStatus(confirmed, "CONFIRMED");
		long closed = open(match(host, court, base.plus(1, ChronoUnit.HOURS))
				.recruitmentDeadline(clock.instant().minusSeconds(1)));
		long recruiting = open(match(host, court, base.plus(2, ChronoUnit.HOURS)));
		cancel(open(match(host, court, base)));
		long completed = open(match(host, court, base.plus(3, ChronoUnit.HOURS)));
		changeStatus(completed, "COMPLETED");
		var other = member(Gender.FEMALE);
		open(match(other, court, base));
		changeStatus(open(match(other, court, base)), "CONFIRMED");

		assertThat(matchIds(mine(host, "statuses", "RECRUITING,CONFIRMED")))
				.containsExactly(finallyClosed, confirmed, closed, recruiting, completed);
		assertThat(matchIds(mine(host, "statuses", "CONFIRMED", "statuses", "RECRUITING")))
				.containsExactly(finallyClosed, confirmed, closed, recruiting, completed);
		assertThat(matchIds(mine(host, "statuses", "RECRUITING")))
				.containsExactly(finallyClosed, closed, recruiting);
		mine(host, "statuses", "CONFIRMED").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.items[0].matchId").value(confirmed))
				.andExpect(jsonPath("$.result.items[0].matchStatus").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.items[1].matchId").value(completed))
				.andExpect(jsonPath("$.result.items[1].matchStatus").value("COMPLETED"));
	}

	@Test
	void keepsTheRecruitingListWhenStatusesAreBlankAndOnTheProfile() throws Exception {
		var court = court(MAPO);
		long recruiting = open(match(host, court, base));
		open(match(host, court, base).recruitmentDeadline(clock.instant().minusSeconds(1)));
		changeStatus(open(match(host, court, base)), "CONFIRMED");

		assertThat(matchIds(mine(host, "statuses", ""))).containsExactly(recruiting);
		assertThat(matchIds(hosted(member(Gender.FEMALE), host, "statuses", "RECRUITING,CONFIRMED")))
				.containsExactly(recruiting);
	}

	@ParameterizedTest
	@ValueSource(strings = {"CANCELED", "COMPLETED", "RECRUITING,CANCELED", "RECRUITING,", "UNKNOWN"})
	void rejectsStatusesThatCannotBeListed(String statuses) throws Exception {
		mine(host, "statuses", statuses).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
	}

	@Test
	void pagesThroughMatchesOfTheGivenStatuses() throws Exception {
		var court = court(MAPO);
		open(match(host, court, base).recruitmentDeadline(clock.instant().minusSeconds(1)));
		long confirmed = open(match(host, court, base.plus(1, ChronoUnit.HOURS)));
		changeStatus(confirmed, "CONFIRMED");

		mine(host, "statuses", "RECRUITING,CONFIRMED", "size", "1", "page", "1").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items.length()").value(1))
				.andExpect(jsonPath("$.result.items[0].matchId").value(confirmed))
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.hasNext").value(false));
		mine(host, "statuses", "RECRUITING,CONFIRMED", "size", "1", "page", "2").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MATCH_PAGE_OUT_OF_RANGE"));
		mine(member(Gender.FEMALE), "statuses", "CONFIRMED").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items").isEmpty())
				.andExpect(jsonPath("$.result.totalElements").value(0));
	}

	@Test
	void showsHostedMatchesOnTheProfileToVisitorsAndTheHost() throws Exception {
		var court = court(MAPO);
		long later = open(match(host, court, base.plus(2, ChronoUnit.HOURS)));
		long earlier = open(match(host, court, base.plus(1, ChronoUnit.HOURS)));
		var visitor = member(Gender.FEMALE);
		open(match(visitor, court, base));

		for (User viewer : List.of(visitor, host)) {
			hosted(viewer, host).andExpect(status().isOk())
					.andExpect(jsonPath("$.result.totalElements").value(2))
					.andExpect(jsonPath("$.result.items[0].matchId").value(earlier))
					.andExpect(jsonPath("$.result.items[0].currentParticipantCount").value(1))
					.andExpect(jsonPath("$.result.items[0].capacity").value(3))
					.andExpect(jsonPath("$.result.items[1].matchId").value(later));
		}
		hosted(visitor, host, "size", "1").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items.length()").value(1))
				.andExpect(jsonPath("$.result.items[0].matchId").value(earlier))
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.hasNext").value(true));
	}

	@Test
	void returnsAnEmptyPageWhenThereIsNoRecruitingMatch() throws Exception {
		for (ResultActions result : List.of(mine(host), hosted(member(Gender.FEMALE), host))) {
			result.andExpect(status().isOk())
					.andExpect(jsonPath("$.result.items").isEmpty())
					.andExpect(jsonPath("$.result.totalElements").value(0));
		}
	}

	@Test
	void pagesThroughBothListsAndRejectsPagesOutOfRange() throws Exception {
		var court = court(MAPO);
		open(match(host, court, base));
		long second = open(match(host, court, base.plus(1, ChronoUnit.HOURS)));

		mine(host, "size", "1", "page", "1").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].matchId").value(second))
				.andExpect(jsonPath("$.result.hasNext").value(false));
		hosted(host, host, "size", "1", "page", "1").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].matchId").value(second));
		for (ResultActions result : List.of(mine(host, "size", "1", "page", "2"),
				hosted(host, host, "size", "1", "page", "2"))) {
			result.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("MATCH_PAGE_OUT_OF_RANGE"));
		}
	}

	@ParameterizedTest
	@CsvSource({"size, 0", "size, 51", "page, -1", "page, 10001"})
	void rejectsInvalidPageValues(String name, String value) throws Exception {
		for (ResultActions result : List.of(mine(host, name, value), hosted(host, host, name, value))) {
			result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
		}
	}

	@Test
	void hidesMissingAndNotOnboardedMembersAndRequiresOnboardingForProfiles() throws Exception {
		var pending = User.signUp();
		entityManager.persist(pending);
		entityManager.flush();

		for (Long userId : List.of(pending.getId(), Long.MAX_VALUE)) {
			hosted(host, userId).andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
		}
		hosted(pending, host).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("COMMON403"));
	}

	@Test
	void requiresAuthentication() throws Exception {
		mvc.perform(get("/api/v1/host/matches")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/v1/users/{userId}/hosted-matches", host.getId())).andExpect(status().isUnauthorized());
	}

	@Test
	void runsTheSameNumberOfQueriesRegardlessOfTheNumberOfMatches() throws Exception {
		open(match(host, court(MAPO), base));
		String auth = bearer(host);
		long mine = countQueries(auth, "/api/v1/host/matches", 1);
		long byStatus = countQueries(auth, "/api/v1/host/matches?statuses=RECRUITING,CONFIRMED", 1);
		long hosted = countQueries(auth, "/api/v1/users/" + host.getId() + "/hosted-matches", 1);

		open(match(host, court(JUNG), base.plus(1, ChronoUnit.HOURS)));
		open(match(host, court(null), base.plus(2, ChronoUnit.HOURS)));

		assertThat(countQueries(auth, "/api/v1/host/matches", 3)).isEqualTo(mine);
		assertThat(countQueries(auth, "/api/v1/host/matches?statuses=RECRUITING,CONFIRMED", 3)).isEqualTo(byStatus);
		assertThat(countQueries(auth, "/api/v1/users/" + host.getId() + "/hosted-matches", 3)).isEqualTo(hosted);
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

	private ResultActions mine(User user, String... params) throws Exception {
		return list(user, "/api/v1/host/matches", params);
	}

	private ResultActions hosted(User viewer, User target, String... params) throws Exception {
		return hosted(viewer, target.getId(), params);
	}

	private ResultActions hosted(User viewer, Long userId, String... params) throws Exception {
		return list(viewer, "/api/v1/users/" + userId + "/hosted-matches", params);
	}

	private ResultActions list(User user, String path, String... params) throws Exception {
		var request = get(path).header("Authorization", bearer(user));
		for (int i = 0; i < params.length; i += 2) {
			request.param(params[i], params[i + 1]);
		}
		return mvc.perform(request);
	}

	private List<Long> matchIds(ResultActions result) throws Exception {
		String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return JsonPath.<List<Number>>read(body, "$.result.items[*].matchId").stream().map(Number::longValue).toList();
	}

	private Match.MatchBuilder match(User host, Court court, Instant startsAt) {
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

	private void changeStatus(long matchId, String status) {
		jdbc.update("update match set status = ? where id = ?", status, matchId);
	}

	private void cancel(long matchId) {
		jdbc.update("update match set status = 'CANCELED', cancel_reason = 'WEATHER', canceled_at = ? where id = ?",
				Timestamp.from(clock.instant()), matchId);
	}

	private void confirm(long matchId, User participant) {
		var application = EntityFixtures.matchApplication(entityManager.find(Match.class, matchId), participant);
		entityManager.persist(application);
		entityManager.flush();
		jdbc.update("update match_application set status = 'CONFIRMED' where id = ?", application.getId());
	}

	private Court court(String areaCode) {
		var court = Court.builder().area(areaCode == null ? null : areas.findByCode(areaCode).orElseThrow())
				.name("내 매치 테스트 코트").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		return court;
	}

	private User member(Gender gender) {
		var user = EntityFixtures.user(entityManager, "호스팅" + UUID.randomUUID().toString().substring(0, 8), gender);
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
