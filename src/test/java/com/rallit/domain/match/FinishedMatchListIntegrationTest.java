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
class FinishedMatchListIntegrationTest extends IntegrationTestSupport {

	private static final String PATH = "/api/v1/users/me/matches/finished";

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
	void listsHostedAndJoinedMatchesEndedWithinSeventyTwoHoursByResultConfirmTime() throws Exception {
		Instant hostedEndsAt = now.minus(1, ChronoUnit.HOURS);
		long hosted = open(match(me, hostedEndsAt));
		confirm(hosted, member(Gender.FEMALE));
		Instant joinedEndsAt = now.minus(70, ChronoUnit.HOURS);
		long joined = open(match(member(Gender.FEMALE), joinedEndsAt));
		confirm(joined, me);
		changeStatus(joined, "CONFIRMED");

		String body = finished(me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.items[0].resultConfirmAt")
						.value(joinedEndsAt.plus(72, ChronoUnit.HOURS).toString()))
				.andExpect(jsonPath("$.result.items[0].match.matchStatus").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.items[0].match.endsAt").value(joinedEndsAt.toString()))
				.andExpect(jsonPath("$.result.items[0].match.currentParticipantCount").value(2))
				.andExpect(jsonPath("$.result.items[0].match.capacity").value(3))
				.andExpect(jsonPath("$.result.items[1].resultConfirmAt")
						.value(hostedEndsAt.plus(72, ChronoUnit.HOURS).toString()))
				.andExpect(jsonPath("$.result.items[1].match.matchStatus").value("RECRUITING"))
				.andExpect(jsonPath("$.result.items[1].match.courtName").value("종료 매치 테스트 코트"))
				.andReturn().getResponse().getContentAsString();

		assertThat(JsonPath.<List<Number>>read(body, "$.result.items[*].match.matchId"))
				.extracting(Number::longValue).containsExactly(joined, hosted);
	}

	@Test
	void excludesMatchesOutsideTheWindowCanceledOrWithoutMyConfirmedParticipation() throws Exception {
		long justInside = open(match(me, now.minus(72, ChronoUnit.HOURS).plus(1, ChronoUnit.MINUTES)));
		confirm(justInside, member(Gender.FEMALE));
		long included = open(match(me, now.minus(2, ChronoUnit.HOURS)));
		confirm(included, member(Gender.FEMALE));
		long justEnded = open(match(me, now));
		confirm(justEnded, member(Gender.FEMALE));
		long tooOld = open(match(me, now.minus(72, ChronoUnit.HOURS).minus(1, ChronoUnit.MINUTES)));
		confirm(tooOld, member(Gender.FEMALE));
		long inProgress = open(match(me, now.plus(1, ChronoUnit.HOURS)));
		confirm(inProgress, member(Gender.FEMALE));
		long canceled = open(match(me, now.minus(2, ChronoUnit.HOURS)));
		confirm(canceled, member(Gender.FEMALE));
		cancel(canceled);
		long noParticipant = open(match(me, now.minus(2, ChronoUnit.HOURS)));
		apply(noParticipant, member(Gender.FEMALE));
		User otherHost = member(Gender.FEMALE);
		long pendingForMe = open(match(otherHost, now.minus(2, ChronoUnit.HOURS)));
		confirm(pendingForMe, member(Gender.FEMALE));
		apply(pendingForMe, me);
		long rejectedForMe = open(match(otherHost, now.minus(2, ChronoUnit.HOURS)));
		confirm(rejectedForMe, member(Gender.FEMALE));
		reject(apply(rejectedForMe, me));
		long notMine = open(match(otherHost, now.minus(2, ChronoUnit.HOURS)));
		confirm(notMine, member(Gender.MALE));

		assertThat(matchIds(finished(me))).containsExactly(justInside, included, justEnded);
	}

	@Test
	void returnsAnEmptyPageWhenThereIsNoFinishedMatch() throws Exception {
		finished(me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items").isEmpty())
				.andExpect(jsonPath("$.result.totalElements").value(0));
	}

	@Test
	void pagesThroughFinishedMatchesAndRejectsPagesOutOfRange() throws Exception {
		long first = open(match(me, now.minus(5, ChronoUnit.HOURS)));
		confirm(first, member(Gender.FEMALE));
		long second = open(match(me, now.minus(1, ChronoUnit.HOURS)));
		confirm(second, member(Gender.FEMALE));

		finished(me, "size", "1").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].match.matchId").value(first))
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.hasNext").value(true));
		finished(me, "size", "1", "page", "1").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].match.matchId").value(second))
				.andExpect(jsonPath("$.result.hasNext").value(false));
		finished(me, "size", "1", "page", "2").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MATCH_PAGE_OUT_OF_RANGE"));
	}

	@ParameterizedTest
	@CsvSource({"size, 0", "size, 51", "page, -1", "page, 10001"})
	void rejectsInvalidPageValues(String name, String value) throws Exception {
		finished(me, name, value).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
	}

	@Test
	void requiresAuthentication() throws Exception {
		mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
	}

	@Test
	void runsTheSameNumberOfQueriesRegardlessOfTheNumberOfMatches() throws Exception {
		confirm(open(match(me, now.minus(1, ChronoUnit.HOURS))), member(Gender.FEMALE));
		String auth = bearer(me);
		long single = countQueries(auth, 1);

		confirm(open(match(me, now.minus(2, ChronoUnit.HOURS))), member(Gender.FEMALE));
		long joined = open(match(member(Gender.FEMALE), now.minus(3, ChronoUnit.HOURS)));
		confirm(joined, me);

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

	private ResultActions finished(User user, String... params) throws Exception {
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
				.recruitmentDeadline(startsAt.minus(1, ChronoUnit.HOURS));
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

	private void confirm(long matchId, User participant) {
		jdbc.update("update match_application set status = 'CONFIRMED' where id = ?", apply(matchId, participant));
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
				.name("종료 매치 테스트 코트").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		return court;
	}

	private User member(Gender gender) {
		var user = EntityFixtures.user(entityManager, "종료" + UUID.randomUUID().toString().substring(0, 8), gender);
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
