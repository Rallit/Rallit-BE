package com.rallit.domain.ranking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.MatchResult;
import com.rallit.domain.match.enums.MatchOutcome;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.service.FavoritePlayerService;
import com.rallit.global.config.TimeConfig;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.hamcrest.Matcher;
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
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class FavoritePlayerRankingIntegrationTest extends IntegrationTestSupport {

	private static final String FAVORITES = "/api/v1/users/me/favorite-players";
	private static final Duration MICROSECOND = Duration.ofNanos(1000);
	private static final Instant NOW = seoul("2027-01-27T15:00");
	private static final Instant YESTERDAY = seoul("2027-01-26T20:00");
	private static final Instant TODAY = seoul("2027-01-27T00:00");
	private static final Instant FIRST_DAY = seoul("2027-01-01T00:00");
	private static final Instant NEXT_MONTH = seoul("2027-02-01T00:00");

	@Autowired private MockMvc mvc;
	@Autowired private TokenSessionService sessions;
	@Autowired private FavoritePlayerService favorites;
	@Autowired private EntityManager entityManager;
	@Autowired private JdbcTemplate jdbc;
	@MockitoBean private Clock clock;

	private Court court;
	private User me;
	private User rival;
	private User third;
	private User stranger;

	@BeforeEach
	void setUp() {
		when(clock.instant()).thenReturn(NOW);
		court = EntityFixtures.court();
		entityManager.persist(court);
		me = member();
		rival = member();
		third = member();
		stranger = member();
	}

	@Test
	void showsTheRankAmongAllMembersThisMonth() throws Exception {
		jdbc.update("update users set profile_image_key = 'profiles/third' where id = ?", third.getId());
		register(rival, third);
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN, stranger, MatchOutcome.WIN, third, MatchOutcome.LOSS));
		confirmed(TODAY, Map.of(third, MatchOutcome.WIN));

		request(FAVORITES, me).andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("COMMON200"))
				.andExpect(players(third, rival))
				.andExpect(jsonPath("$.result.totalElements").value(2))
				.andExpect(jsonPath("$.result.items[0].nickname").value(third.getNickname()))
				.andExpect(jsonPath("$.result.items[0].profileImageUrl")
						.value("/api/v1/users/" + third.getId() + "/profile-image"))
				.andExpect(jsonPath("$.result.items[1].profileImageUrl").value(nullValue()))
				.andExpect(jsonPath("$.result.items[*].rank").value(contains(1, 2)))
				.andExpect(jsonPath("$.result.items[*].rankChange").value(contains(2, -1)))
				.andExpect(jsonPath("$.result.items[*].points").value(contains(5, 4)))
				.andExpect(jsonPath("$.result.items[*].winRate").value(contains(50, 100)))
				.andExpect(jsonPath("$.result.items[*].winStreak").value(contains(1, 1)));
	}

	@Test
	void matchesTheRankingTable() throws Exception {
		User fourth = member();
		register(fourth, third, rival);
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.DRAW, stranger, MatchOutcome.WIN, fourth, MatchOutcome.NO_SHOW));
		confirmed(YESTERDAY.plusSeconds(1), Map.of(third, MatchOutcome.DRAW, me, MatchOutcome.LOSS));
		confirmed(TODAY, Map.of(me, MatchOutcome.WIN, fourth, MatchOutcome.FORFEIT));

		String table = body(request("/api/v1/rankings?period=MONTH", me));
		String list = body(request(FAVORITES, me));

		String values = "['userId','nickname','profileImageUrl','rank','rankChange','points']";
		List<Integer> registered = List.of(id(rival), id(third), id(fourth));
		List<Map<String, Object>> ranked = JsonPath.read(table, "$.result.players.items[*]" + values);
		assertThat(JsonPath.<List<Map<String, Object>>>read(list, "$.result.items[*]" + values))
				.hasSize(3)
				.isEqualTo(ranked.stream().filter(player -> registered.contains(player.get("userId"))).toList());
	}

	@Test
	void putsMembersWithoutARankLastByTheLatestRegistration() throws Exception {
		User fourth = member();
		register(rival, third, fourth);
		confirmed(YESTERDAY, Map.of(third, MatchOutcome.NO_SHOW));

		request(FAVORITES, me).andExpect(players(third, fourth, rival))
				.andExpect(jsonPath("$.result.items[*].rank").value(contains(1, null, null)))
				.andExpect(jsonPath("$.result.items[*].rankChange").value(contains(0, null, null)))
				.andExpect(jsonPath("$.result.items[*].points").value(contains(-3, 0, 0)))
				.andExpect(jsonPath("$.result.items[*].winRate").value(contains(nullValue(), nullValue(), nullValue())))
				.andExpect(jsonPath("$.result.items[*].winStreak").value(contains(0, 0, 0)));
	}

	@Test
	void keepsTheOrderWhenTheSamePlayerIsRegisteredAgain() throws Exception {
		register(rival, third);

		register(rival);

		request(FAVORITES, me).andExpect(players(third, rival));
	}

	@Test
	void movesAPlayerToTheFrontWhenRegisteredAfterRemoval() throws Exception {
		register(rival, third);

		favorites.remove(me.getId(), rival.getId());
		register(rival);

		request(FAVORITES, me).andExpect(players(rival, third));
	}

	@Test
	void showsOnlyThePlayersIRegistered() throws Exception {
		register(rival);
		favorites.add(rival.getId(), third.getId());
		favorites.add(third.getId(), me.getId());

		request(FAVORITES, me).andExpect(players(rival));
		request(FAVORITES, stranger).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items").isEmpty())
				.andExpect(jsonPath("$.result.hasNext").value(false))
				.andExpect(jsonPath("$.result.totalElements").value(0));
	}

	@Test
	void leavesOutWithdrawnMembersAndTheirCount() throws Exception {
		register(rival, third);
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN, third, MatchOutcome.LOSS));
		jdbc.update("update users set status = 'WITHDRAWN' where id = ?", rival.getId());

		request(FAVORITES, me).andExpect(players(third))
				.andExpect(jsonPath("$.result.items[0].rank").value(1))
				.andExpect(jsonPath("$.result.totalElements").value(1));
	}

	@Test
	void splitsRankedAndUnrankedMembersIntoPages() throws Exception {
		User fourth = member();
		register(fourth, third, rival);
		confirmed(YESTERDAY, Map.of(stranger, MatchOutcome.WIN, rival, MatchOutcome.DRAW, third, MatchOutcome.LOSS));

		request(FAVORITES + "?size=1", me).andExpect(players(rival))
				.andExpect(jsonPath("$.result.items[0].rank").value(2))
				.andExpect(jsonPath("$.result.hasNext").value(true))
				.andExpect(jsonPath("$.result.totalElements").value(3));
		request(FAVORITES + "?size=2&page=1", me).andExpect(players(fourth))
				.andExpect(jsonPath("$.result.hasNext").value(false))
				.andExpect(jsonPath("$.result.totalElements").value(3));
		request(FAVORITES + "?size=2&page=10000", me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items").isEmpty())
				.andExpect(jsonPath("$.result.totalElements").value(3));
	}

	@Test
	void startsAgainAtMidnightOnTheFirstDayInSeoul() throws Exception {
		register(rival);
		confirmed(FIRST_DAY.minus(MICROSECOND), Map.of(rival, MatchOutcome.WIN));
		confirmed(FIRST_DAY, Map.of(rival, MatchOutcome.WIN));

		when(clock.instant()).thenReturn(FIRST_DAY);
		request(FAVORITES, me).andExpect(jsonPath("$.result.items[0].rank").value(1))
				.andExpect(jsonPath("$.result.items[0].rankChange").value(nullValue()))
				.andExpect(jsonPath("$.result.items[0].points").value(4))
				.andExpect(jsonPath("$.result.items[0].winStreak").value(1));
	}

	@Test
	void leavesOutAResultOfTheNextMonthUntilTheMonthEnds() throws Exception {
		register(rival);
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN));
		confirmed(NEXT_MONTH, Map.of(rival, MatchOutcome.LOSS));

		when(clock.instant()).thenReturn(NEXT_MONTH.minus(MICROSECOND));
		request(FAVORITES, me).andExpect(jsonPath("$.result.items[0].points").value(4))
				.andExpect(jsonPath("$.result.items[0].winStreak").value(1));
	}

	@ParameterizedTest
	@CsvSource({
			"WIN WIN WIN, 3",
			"LOSS WIN WIN, 2",
			"WIN DRAW WIN, 1",
			"WIN LOSS, 0",
			"WIN DRAW, 0",
			"WIN FORFEIT, 0",
			"WIN ATTENDED WIN, 2",
			"WIN NO_SHOW, 1",
			"ATTENDED, 0",
			"NO_SHOW, 0"
	})
	void countsWinsInARowFromTheLatestResult(String outcomes, int winStreak) throws Exception {
		register(rival);
		Instant confirmedAt = seoul("2027-01-10T10:00");
		for (String outcome : outcomes.split(" ")) {
			confirmed(confirmedAt, Map.of(rival, MatchOutcome.valueOf(outcome)));
			confirmedAt = confirmedAt.plus(Duration.ofDays(1));
		}

		request(FAVORITES, me).andExpect(jsonPath("$.result.items[0].winStreak").value(winStreak));
	}

	@Test
	void countsEachMemberSeparately() throws Exception {
		register(rival, third);
		confirmed(seoul("2027-01-10T10:00"), Map.of(rival, MatchOutcome.WIN, third, MatchOutcome.WIN));
		confirmed(seoul("2027-01-11T10:00"), Map.of(rival, MatchOutcome.WIN, third, MatchOutcome.LOSS));
		confirmed(seoul("2027-01-12T10:00"), Map.of(rival, MatchOutcome.WIN, third, MatchOutcome.WIN));

		request(FAVORITES, me).andExpect(players(rival, third))
				.andExpect(jsonPath("$.result.items[*].winStreak").value(contains(3, 1)));
	}

	@Test
	void keepsTheStreakAfterALossInAnUnrankedMatch() throws Exception {
		register(rival);
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN));
		RankingFixtures.result(entityManager,
				RankingFixtures.unrankedMatch(entityManager, court, me, TODAY), Map.of(rival, MatchOutcome.LOSS));

		request(FAVORITES, me).andExpect(jsonPath("$.result.items[0].winStreak").value(1));
	}

	@Test
	void joinsTheWinsAroundAVoidedLoss() throws Exception {
		register(rival);
		confirmed(seoul("2027-01-10T10:00"), Map.of(rival, MatchOutcome.WIN));
		MatchResult loss = confirmed(seoul("2027-01-11T10:00"), Map.of(rival, MatchOutcome.LOSS));
		confirmed(seoul("2027-01-12T10:00"), Map.of(rival, MatchOutcome.WIN));
		loss.voidByReports();

		request(FAVORITES, me).andExpect(jsonPath("$.result.items[0].winStreak").value(2));
	}

	@Test
	void followsTheEndOfTheMatchEvenWhenAnEarlierResultIsSavedLater() throws Exception {
		register(rival);
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN));
		confirmed(YESTERDAY.minus(Duration.ofHours(1)), Map.of(rival, MatchOutcome.LOSS));

		request(FAVORITES, me).andExpect(jsonPath("$.result.items[0].winStreak").value(1));
	}

	@Test
	void takesTheLaterSavedResultFirstWhenTwoMatchesEndTogether() throws Exception {
		register(rival, third);
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.LOSS, third, MatchOutcome.WIN));
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN, third, MatchOutcome.LOSS));

		request(FAVORITES, me).andExpect(players(rival, third))
				.andExpect(jsonPath("$.result.items[*].winStreak").value(contains(1, 0)));
	}

	@ParameterizedTest
	@ValueSource(strings = {"?page=-1", "?page=10001", "?page=x", "?size=0", "?size=51"})
	void rejectsUnknownValues(String query) throws Exception {
		request(FAVORITES + query, me).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
	}

	private void register(User... players) {
		Stream.of(players).forEach(player -> favorites.add(me.getId(), player.getId()));
	}

	private MatchResult confirmed(Instant confirmedAt, Map<User, MatchOutcome> outcomes) {
		return RankingFixtures.result(entityManager,
				RankingFixtures.rankedMatch(entityManager, court, me, confirmedAt), outcomes);
	}

	private ResultActions request(String path, User user) throws Exception {
		entityManager.flush();
		entityManager.clear();
		return mvc.perform(get(path).header("Authorization",
				"Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken()));
	}

	private static String body(ResultActions response) throws Exception {
		return response.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	private static ResultMatcher players(User... users) {
		Matcher<Iterable<? extends Integer>> ids = contains(Stream.of(users)
				.map(FavoritePlayerRankingIntegrationTest::id).toArray(Integer[]::new));
		return jsonPath("$.result.items[*].userId").value(ids);
	}

	private static Integer id(User user) {
		return user.getId().intValue();
	}

	private User member() {
		return RankingFixtures.member(entityManager);
	}

	private static Instant seoul(String dateTime) {
		return LocalDateTime.parse(dateTime).atZone(TimeConfig.SERVICE_ZONE).toInstant();
	}
}
