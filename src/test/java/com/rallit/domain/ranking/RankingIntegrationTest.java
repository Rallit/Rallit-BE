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
import java.util.Set;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.dto.request.MatchGameRequest;
import com.rallit.domain.match.dto.request.MatchResultReportRequest;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchResult;
import com.rallit.domain.match.enums.MatchOutcome;
import com.rallit.domain.match.enums.MatchResultReportReason;
import com.rallit.domain.match.service.MatchResultConfirmationJob;
import com.rallit.domain.match.service.MatchResultService;
import com.rallit.domain.ranking.enums.RankingPeriod;
import com.rallit.domain.user.entity.User;
import com.rallit.global.config.TimeConfig;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.hamcrest.Matcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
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
class RankingIntegrationTest extends IntegrationTestSupport {

	private static final String LIST = "/api/v1/rankings";
	private static final String MINE = "/api/v1/rankings/me";
	private static final String PREVIOUS = "/api/v1/rankings/previous";
	private static final Duration MICROSECOND = Duration.ofNanos(1000);
	private static final Instant NOW = seoul("2027-01-27T15:00");
	private static final Instant YESTERDAY = seoul("2027-01-26T20:00");
	private static final Instant TODAY = seoul("2027-01-27T00:00");

	@Autowired private MockMvc mvc;
	@Autowired private TokenSessionService sessions;
	@Autowired private MatchResultService results;
	@Autowired private MatchResultConfirmationJob job;
	@Autowired private EntityManager entityManager;
	@Autowired private JdbcTemplate jdbc;
	@MockitoBean private Clock clock;

	private Court court;
	private User me;
	private User rival;
	private User third;

	@BeforeEach
	void setUp() {
		when(clock.instant()).thenReturn(NOW);
		court = EntityFixtures.court();
		entityManager.persist(court);
		me = member();
		rival = member();
		third = member();
	}

	@Test
	void showsThisMonthByDefault() throws Exception {
		jdbc.update("update users set ntrp = 4.0, profile_image_key = 'profiles/rival' where id = ?", rival.getId());
		confirmed(seoul("2027-01-03T10:00"), Map.of(rival, MatchOutcome.WIN, me, MatchOutcome.LOSS));
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.DRAW, me, MatchOutcome.DRAW));

		request(LIST, me).andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("COMMON200"))
				.andExpect(jsonPath("$.result.startDate").value("2027-01-01"))
				.andExpect(jsonPath("$.result.endDate").value("2027-01-31"))
				.andExpect(jsonPath("$.result.remainingDays").value(4))
				.andExpect(jsonPath("$.result.players.totalElements").value(2))
				.andExpect(jsonPath("$.result.players.items[0].rank").value(1))
				.andExpect(jsonPath("$.result.players.items[0].rankChange").value(0))
				.andExpect(jsonPath("$.result.players.items[0].userId").value(rival.getId()))
				.andExpect(jsonPath("$.result.players.items[0].nickname").value(rival.getNickname()))
				.andExpect(jsonPath("$.result.players.items[0].profileImageUrl")
						.value("/api/v1/users/" + rival.getId() + "/profile-image"))
				.andExpect(jsonPath("$.result.players.items[0].ntrp").value("4.0+"))
				.andExpect(jsonPath("$.result.players.items[0].wins").value(1))
				.andExpect(jsonPath("$.result.players.items[0].draws").value(1))
				.andExpect(jsonPath("$.result.players.items[0].losses").value(0))
				.andExpect(jsonPath("$.result.players.items[0].matchCount").value(2))
				.andExpect(jsonPath("$.result.players.items[0].points").value(6))
				.andExpect(jsonPath("$.result.players.items[1].profileImageUrl").value(nullValue()))
				.andExpect(jsonPath("$.result.players.items[1].ntrp").value("3.0"))
				.andExpect(jsonPath("$.result.players.items[1].points").value(3))
				.andExpect(jsonPath("$.result.nearMe[*].userId").value(contains(id(rival), id(me))));
	}

	@Test
	void showsThisWeekFromMonday() throws Exception {
		confirmed(seoul("2027-01-24T23:00"), Map.of(rival, MatchOutcome.WIN));
		confirmed(YESTERDAY, Map.of(me, MatchOutcome.LOSS));

		request(LIST + "?period=WEEK&size=3", me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.startDate").value("2027-01-25"))
				.andExpect(jsonPath("$.result.endDate").value("2027-01-31"))
				.andExpect(jsonPath("$.result.remainingDays").value(4))
				.andExpect(users(me));
		request(LIST + "?period=MONTH", me).andExpect(users(rival, me));
	}

	@ParameterizedTest
	@CsvSource({
			"WEEK, 2027-02-01T00:00, 2027-01-25, 2027-02-01",
			"MONTH, 2027-02-01T00:00, 2027-01-01, 2027-02-01",
			"MONTH, 2027-01-01T00:00, 2026-12-01, 2027-01-01"
	})
	void splitsThePeriodsExactlyAtMidnightInSeoul(String period, String midnight, String previousStart,
			String currentStart) throws Exception {
		Instant start = seoul(midnight);
		confirmed(start.minus(MICROSECOND), Map.of(rival, MatchOutcome.WIN));
		confirmed(start, Map.of(me, MatchOutcome.LOSS));

		at(start.minus(MICROSECOND));
		request(LIST + "?period=" + period, me).andExpect(jsonPath("$.result.startDate").value(previousStart))
				.andExpect(jsonPath("$.result.remainingDays").value(0))
				.andExpect(users(rival));

		at(start);
		request(LIST + "?period=" + period, me).andExpect(jsonPath("$.result.startDate").value(currentStart))
				.andExpect(users(me));
		request(PREVIOUS + "?period=" + period, me)
				.andExpect(jsonPath("$.result.startDate").value(previousStart))
				.andExpect(jsonPath("$.result.winner.userId").value(rival.getId()))
				.andExpect(jsonPath("$.result.me").value(nullValue()));
	}

	@ParameterizedTest
	@CsvSource(nullValues = "null", value = {
			"WIN, 1, 0, 0, 100, 1, 4",
			"DRAW, 0, 1, 0, null, 1, 2",
			"LOSS, 0, 0, 1, 0, 1, 1",
			"FORFEIT, 0, 0, 1, 0, 1, -3",
			"ATTENDED, 0, 0, 0, null, 1, 1",
			"NO_SHOW, 0, 0, 0, null, 0, -3"
	})
	void countsAMatchOnceByItsOutcome(MatchOutcome outcome, int wins, int draws, int losses, Integer winRate,
			int matchCount, int points) throws Exception {
		confirmed(YESTERDAY, Map.of(me, outcome));

		request(MINE, me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.rank").value(1))
				.andExpect(jsonPath("$.result.wins").value(wins))
				.andExpect(jsonPath("$.result.draws").value(draws))
				.andExpect(jsonPath("$.result.losses").value(losses))
				.andExpect(jsonPath("$.result.winRate").value(winRate))
				.andExpect(jsonPath("$.result.matchCount").value(matchCount))
				.andExpect(jsonPath("$.result.points").value(points));
	}

	@Test
	void putsTheEarlierLastResultFirstWithinTheSameRank() throws Exception {
		confirmed(seoul("2027-01-25T10:00"), Map.of(me, MatchOutcome.DRAW));
		confirmed(seoul("2027-01-25T11:00"), Map.of(rival, MatchOutcome.WIN));
		confirmed(seoul("2027-01-25T12:00"), Map.of(me, MatchOutcome.DRAW));

		request(LIST, me).andExpect(users(rival, me))
				.andExpect(jsonPath("$.result.players.items[*].rank").value(contains(1, 1)));
	}

	@Test
	void leavesOutUnrankedMatches() throws Exception {
		confirmed(seoul("2027-01-25T10:00"), Map.of(me, MatchOutcome.LOSS));
		confirmed(seoul("2027-01-25T11:00"), Map.of(rival, MatchOutcome.LOSS));
		RankingFixtures.result(entityManager,
				RankingFixtures.unrankedMatch(entityManager, court, me, YESTERDAY),
				Map.of(me, MatchOutcome.WIN, third, MatchOutcome.WIN));

		request(LIST, me).andExpect(users(me, rival))
				.andExpect(jsonPath("$.result.players.items[0].points").value(1))
				.andExpect(jsonPath("$.result.players.items[0].matchCount").value(1));
	}

	@Test
	void leavesOutWithdrawnMembers() throws Exception {
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN, me, MatchOutcome.LOSS));
		jdbc.update("update users set status = 'WITHDRAWN' where id = ?", rival.getId());

		request(LIST, me).andExpect(users(me))
				.andExpect(jsonPath("$.result.players.items[0].rank").value(1))
				.andExpect(jsonPath("$.result.players.items[0].rankChange").value(0));
	}

	@ParameterizedTest
	@EnumSource(RankingPeriod.class)
	void comparesWithTheRankAtMidnightToday(RankingPeriod period) throws Exception {
		User newcomer = member();
		confirmed(TODAY.minus(MICROSECOND), Map.of(me, MatchOutcome.LOSS, rival, MatchOutcome.WIN,
				third, MatchOutcome.DRAW));
		confirmed(TODAY, Map.of(me, MatchOutcome.WIN, newcomer, MatchOutcome.WIN));

		request(LIST + "?period=" + period, me).andExpect(users(me, rival, newcomer, third))
				.andExpect(jsonPath("$.result.players.items[*].rank").value(contains(1, 2, 2, 4)))
				.andExpect(jsonPath("$.result.players.items[*].rankChange").value(contains(2, -1, null, -2)));
		request(MINE + "?period=" + period, me).andExpect(jsonPath("$.result.rankChange").value(2));
	}

	@Test
	void comparesTheMatchCountRankWithTheMatchCountRank() throws Exception {
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN));
		confirmed(YESTERDAY.plusSeconds(1), Map.of(me, MatchOutcome.LOSS));
		confirmed(TODAY, Map.of(me, MatchOutcome.LOSS));

		request(LIST + "?sort=MATCHES", me).andExpect(users(me, rival))
				.andExpect(jsonPath("$.result.players.items[*].rank").value(contains(1, 2)))
				.andExpect(jsonPath("$.result.players.items[*].rankChange").value(contains(0, -1)));
		request(LIST + "?sort=POINTS", me).andExpect(users(rival, me))
				.andExpect(jsonPath("$.result.players.items[*].rankChange").value(contains(0, 0)));
	}

	@ParameterizedTest
	@EnumSource(RankingPeriod.class)
	void hasNoRankChangeOnTheFirstDay(RankingPeriod period) throws Exception {
		at(seoul("2027-02-01T09:00"));
		confirmed(seoul("2027-01-31T20:00"), Map.of(me, MatchOutcome.LOSS, rival, MatchOutcome.WIN));
		confirmed(seoul("2027-02-01T08:00"), Map.of(me, MatchOutcome.WIN));

		request(LIST + "?period=" + period, me).andExpect(users(me))
				.andExpect(jsonPath("$.result.players.items[0].rankChange").value(nullValue()));
	}

	@Test
	void splitsTheTableIntoPagesAndKeepsThePlayersNextToMe() throws Exception {
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN, third, MatchOutcome.DRAW, me, MatchOutcome.LOSS));

		request(LIST + "?size=2", me).andExpect(users(rival, third))
				.andExpect(jsonPath("$.result.players.hasNext").value(true))
				.andExpect(jsonPath("$.result.players.totalElements").value(3))
				.andExpect(jsonPath("$.result.nearMe[*].userId").value(contains(id(third), id(me))));
		request(LIST + "?size=2&page=1", me).andExpect(users(me))
				.andExpect(jsonPath("$.result.players.items[0].rank").value(3))
				.andExpect(jsonPath("$.result.players.hasNext").value(false))
				.andExpect(jsonPath("$.result.nearMe[*].userId").value(contains(id(third), id(me))));
	}

	@Test
	void showsAnEmptyPageAfterTheLastPlayer() throws Exception {
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN, me, MatchOutcome.LOSS));

		request(LIST + "?size=2&page=10000", me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.players.items").isEmpty())
				.andExpect(jsonPath("$.result.players.hasNext").value(false))
				.andExpect(jsonPath("$.result.players.totalElements").value(2))
				.andExpect(jsonPath("$.result.nearMe[*].userId").value(contains(id(rival), id(me))));
	}

	@Test
	void showsMyRecordAndThePointsToTheNextRank() throws Exception {
		confirmed(seoul("2027-01-25T10:00"), Map.of(me, MatchOutcome.WIN, rival, MatchOutcome.WIN));
		confirmed(seoul("2027-01-25T15:00"), Map.of(me, MatchOutcome.WIN, rival, MatchOutcome.WIN));
		confirmed(YESTERDAY, Map.of(me, MatchOutcome.LOSS, rival, MatchOutcome.WIN));

		request(MINE, me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.rank").value(2))
				.andExpect(jsonPath("$.result.points").value(9))
				.andExpect(jsonPath("$.result.wins").value(2))
				.andExpect(jsonPath("$.result.losses").value(1))
				.andExpect(jsonPath("$.result.winRate").value(67))
				.andExpect(jsonPath("$.result.matchCount").value(3))
				.andExpect(jsonPath("$.result.pointsToNextRank").value(3));
		request(MINE, rival).andExpect(jsonPath("$.result.pointsToNextRank").value(nullValue()));
	}

	@Test
	void showsMyRankOfTheChosenPeriod() throws Exception {
		confirmed(seoul("2027-01-24T20:00"), Map.of(rival, MatchOutcome.WIN));
		confirmed(YESTERDAY, Map.of(me, MatchOutcome.LOSS));

		request(MINE + "?period=WEEK", me).andExpect(jsonPath("$.result.rank").value(1))
				.andExpect(jsonPath("$.result.pointsToNextRank").value(nullValue()));
		request(MINE, me).andExpect(jsonPath("$.result.rank").value(2))
				.andExpect(jsonPath("$.result.pointsToNextRank").value(3));
	}

	@ParameterizedTest
	@EnumSource(RankingPeriod.class)
	void showsAnotherMemberTheSameRankAsTheTable(RankingPeriod period) throws Exception {
		confirmed(YESTERDAY, Map.of(me, MatchOutcome.WIN, rival, MatchOutcome.LOSS, third, MatchOutcome.DRAW));
		confirmed(TODAY, Map.of(rival, MatchOutcome.WIN, third, MatchOutcome.LOSS));

		request(LIST + "?period=" + period, me).andExpect(users(rival, me, third));
		for (int index = 0; index < 3; index++) {
			User member = List.of(rival, me, third).get(index);
			String row = "$.result.players.items[" + index + "]";
			String table = body(LIST + "?period=" + period, me);
			var summary = request(LIST + "/" + member.getId() + "?period=" + period, me).andExpect(status().isOk());
			for (String field : List.of("rank", "rankChange", "points", "wins", "draws", "losses", "matchCount")) {
				summary.andExpect(jsonPath("$.result." + field).value((Object) JsonPath.read(table, row + "." + field)));
			}
			assertThat(body(LIST + "/" + member.getId() + "?period=" + period, me))
					.isEqualTo(body(MINE + "?period=" + period, member));
		}
		request(LIST + "/" + rival.getId() + "?period=" + period, me)
				.andExpect(jsonPath("$.result.rank").value(1))
				.andExpect(jsonPath("$.result.rankChange").value(2))
				.andExpect(jsonPath("$.result.points").value(5))
				.andExpect(jsonPath("$.result.winRate").value(50));
	}

	@Test
	void showsAnotherMembersRankOfTheChosenPeriod() throws Exception {
		confirmed(seoul("2027-01-24T20:00"), Map.of(rival, MatchOutcome.WIN));

		request(LIST + "/" + rival.getId(), me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.rank").value(1))
				.andExpect(jsonPath("$.result.points").value(4));
		request(LIST + "/" + rival.getId() + "?period=WEEK", me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.rank").value(nullValue()))
				.andExpect(jsonPath("$.result.rankChange").value(nullValue()))
				.andExpect(jsonPath("$.result.points").value(0))
				.andExpect(jsonPath("$.result.winRate").value(nullValue()))
				.andExpect(jsonPath("$.result.matchCount").value(0));
	}

	@Test
	void hidesTheRankOfMembersWithoutAProfile() throws Exception {
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN));
		jdbc.update("update users set status = 'WITHDRAWN' where id = ?", rival.getId());
		User onboarding = User.signUp();
		entityManager.persist(onboarding);

		for (long id : new long[] {rival.getId(), onboarding.getId(), Long.MAX_VALUE}) {
			request(LIST + "/" + id, me).andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
		}
	}

	@Test
	void showsAnEmptyRanking() throws Exception {
		request(LIST + "?period=WEEK&size=3", me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.startDate").value("2027-01-25"))
				.andExpect(jsonPath("$.result.players.items").isEmpty())
				.andExpect(jsonPath("$.result.players.totalElements").value(0))
				.andExpect(jsonPath("$.result.nearMe").isEmpty());
	}

	@Test
	void showsNoPreviousResult() throws Exception {
		request(PREVIOUS, me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.startDate").value("2027-01-18"))
				.andExpect(jsonPath("$.result.endDate").value("2027-01-24"))
				.andExpect(jsonPath("$.result.winner").value(nullValue()))
				.andExpect(jsonPath("$.result.me").value(nullValue()));
	}

	@Test
	void showsNoRankWhenIHaveNoResult() throws Exception {
		confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN));

		request(MINE, me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.rank").value(nullValue()))
				.andExpect(jsonPath("$.result.rankChange").value(nullValue()))
				.andExpect(jsonPath("$.result.points").value(0))
				.andExpect(jsonPath("$.result.winRate").value(nullValue()))
				.andExpect(jsonPath("$.result.matchCount").value(0))
				.andExpect(jsonPath("$.result.pointsToNextRank").value(nullValue()));
		request(LIST, me).andExpect(users(rival)).andExpect(jsonPath("$.result.nearMe").isEmpty());
	}

	@Test
	void showsLastWeekAndLastMonth() throws Exception {
		confirmed(seoul("2026-12-10T10:00"), Map.of(third, MatchOutcome.WIN));
		confirmed(seoul("2027-01-19T10:00"), Map.of(me, MatchOutcome.LOSS, rival, MatchOutcome.WIN));
		confirmed(seoul("2027-01-24T10:00"), Map.of(third, MatchOutcome.WIN));
		confirmed(YESTERDAY, Map.of(me, MatchOutcome.WIN));

		request(PREVIOUS, me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.startDate").value("2027-01-18"))
				.andExpect(jsonPath("$.result.endDate").value("2027-01-24"))
				.andExpect(jsonPath("$.result.winner.userId").value(rival.getId()))
				.andExpect(jsonPath("$.result.winner.nickname").value(rival.getNickname()))
				.andExpect(jsonPath("$.result.winner.points").value(4))
				.andExpect(jsonPath("$.result.me.rank").value(3))
				.andExpect(jsonPath("$.result.me.points").value(1));
		request(PREVIOUS + "?period=MONTH", me).andExpect(jsonPath("$.result.startDate").value("2026-12-01"))
				.andExpect(jsonPath("$.result.endDate").value("2026-12-31"))
				.andExpect(jsonPath("$.result.winner.userId").value(third.getId()))
				.andExpect(jsonPath("$.result.me").value(nullValue()));
	}

	@Test
	void removesAVoidedResultFromThisWeekAndLastWeek() throws Exception {
		MatchResult lastWeek = confirmed(seoul("2027-01-23T10:00"), Map.of(rival, MatchOutcome.WIN));
		confirmed(seoul("2027-01-23T11:00"), Map.of(me, MatchOutcome.LOSS));
		MatchResult thisWeek = confirmed(YESTERDAY, Map.of(rival, MatchOutcome.WIN, me, MatchOutcome.LOSS));

		lastWeek.voidByReports();
		thisWeek.voidByReports();

		request(LIST + "?period=WEEK", me).andExpect(users());
		request(LIST, me).andExpect(users(me));
		request(PREVIOUS + "?period=WEEK", me).andExpect(jsonPath("$.result.winner.userId").value(me.getId()));
	}

	@Test
	void followsAMatchFromItsGamesToTheRankingAndTheReports() throws Exception {
		long matchId = finishedMatch(YESTERDAY);
		recordMyWin(matchId, YESTERDAY);

		at(YESTERDAY.minus(MICROSECOND));
		job.run();
		request(LIST, me).andExpect(users());

		at(NOW);
		job.run();
		request(LIST, me).andExpect(users(me, rival))
				.andExpect(jsonPath("$.result.players.items[*].points").value(contains(4, 1)))
				.andExpect(jsonPath("$.result.players.items[*].rankChange").value(contains(0, 0)));

		for (User reporter : List.of(me, rival)) {
			results.report(reporter.getId(), matchId,
					new MatchResultReportRequest(MatchResultReportReason.RESULT_MISMATCH, null));
		}
		request(LIST, me).andExpect(users());
	}

	@Test
	void leavesOutAMatchWithoutGames() throws Exception {
		finishedMatch(YESTERDAY);

		job.run();

		request(LIST, me).andExpect(users());
	}

	@ParameterizedTest
	@EnumSource(RankingPeriod.class)
	void keepsALateConfirmationInThePeriodItBelongsTo(RankingPeriod period) throws Exception {
		Instant lastMoment = seoul("2027-01-31T23:59");
		recordMyWin(finishedMatch(lastMoment), lastMoment);

		at(seoul("2027-02-01T00:01"));
		job.run();

		request(LIST + "?period=" + period, me).andExpect(users());
		request(PREVIOUS + "?period=" + period, me)
				.andExpect(jsonPath("$.result.winner.userId").value(me.getId()))
				.andExpect(jsonPath("$.result.me.points").value(4));
	}

	@ParameterizedTest
	@ValueSource(strings = {LIST, MINE, PREVIOUS, LIST + "/1"})
	void isOnlyForMembersWhoFinishedOnboarding(String path) throws Exception {
		mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH401"));
		User onboarding = User.signUp();
		entityManager.persist(onboarding);

		request(path, onboarding).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("COMMON403"));
	}

	@ParameterizedTest
	@ValueSource(strings = {LIST + "?period=YEAR", LIST + "?sort=WIN_RATE", LIST + "?page=-1", LIST + "?page=10001",
			LIST + "?page=x", LIST + "?size=0", LIST + "?size=51", MINE + "?period=DAY", PREVIOUS + "?period=DAY",
			LIST + "/x", LIST + "/1?period=DAY"})
	void rejectsUnknownValues(String path) throws Exception {
		request(path, me).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON400"));
	}

	private long finishedMatch(Instant confirmedAt) {
		var match = RankingFixtures.rankedMatch(entityManager, court, me, confirmedAt);
		Instant endsAt = confirmedAt.minus(Match.RESULT_CONFIRM_PERIOD);
		var application = MatchApplication.create(match, rival, endsAt.minus(Duration.ofDays(2)),
				endsAt.minus(Duration.ofHours(3)));
		EntityFixtures.confirm(application, endsAt.minus(Duration.ofDays(1)));
		entityManager.persist(application);
		return match.getId();
	}

	private void recordMyWin(long matchId, Instant confirmedAt) {
		at(confirmedAt.minus(Match.RESULT_CONFIRM_PERIOD));
		results.addGame(me.getId(), matchId,
				new MatchGameRequest(Set.of(me.getId()), Set.of(rival.getId()), Set.of(), null, null));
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

	private String body(String path, User user) throws Exception {
		return request(path, user).andReturn().getResponse().getContentAsString();
	}

	private static ResultMatcher users(User... users) {
		Matcher<Iterable<? extends Integer>> ids = contains(Stream.of(users).map(RankingIntegrationTest::id)
				.toArray(Integer[]::new));
		return users.length == 0 ? jsonPath("$.result.players.items").isEmpty()
				: jsonPath("$.result.players.items[*].userId").value(ids);
	}

	private static Integer id(User user) {
		return user.getId().intValue();
	}

	private void at(Instant now) {
		when(clock.instant()).thenReturn(now);
		entityManager.flush();
		entityManager.clear();
	}

	private User member() {
		return RankingFixtures.member(entityManager);
	}

	private static Instant seoul(String dateTime) {
		return LocalDateTime.parse(dateTime).atZone(TimeConfig.SERVICE_ZONE).toInstant();
	}
}
