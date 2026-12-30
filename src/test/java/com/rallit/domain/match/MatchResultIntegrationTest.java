package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;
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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class MatchResultIntegrationTest extends IntegrationTestSupport {

	private static final ObjectMapper JSON = new ObjectMapper();

	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@Autowired private TokenSessionService sessions;
	@Autowired private Clock clock;

	private Instant endsAt;
	private Court court;
	private User host;
	private User guest;
	private User third;

	@BeforeEach
	void setUp() {
		endsAt = clock.instant().truncatedTo(ChronoUnit.SECONDS).minus(Duration.ofHours(1));
		court = Court.builder().name("결과 테스트 코트").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		host = member();
		guest = member();
		third = member();
	}

	@Test
	void showsAnEmptyResultBeforeAnyGameIsRecorded() throws Exception {
		long matchId = finishedRanked(guest, third);

		result(guest, matchId).andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("COMMON200"))
				.andExpect(jsonPath("$.result.matchId").value(matchId))
				.andExpect(jsonPath("$.result.ranked").value(true))
				.andExpect(jsonPath("$.result.status").value("OPEN"))
				.andExpect(jsonPath("$.result.voidReason").value(nullValue()))
				.andExpect(jsonPath("$.result.resultConfirmAt").value(endsAt.plus(Duration.ofHours(72)).toString()))
				.andExpect(jsonPath("$.result.players[*].userId").value(contains(id(host), id(guest), id(third))))
				.andExpect(jsonPath("$.result.players[0].nickname").value(host.getNickname()))
				.andExpect(jsonPath("$.result.players[0].profileImageUrl").value(nullValue()))
				.andExpect(jsonPath("$.result.players[*].outcome").value(contains(nullValue(), nullValue(), nullValue())))
				.andExpect(jsonPath("$.result.players[*].points").value(contains(0, 0, 0)))
				.andExpect(jsonPath("$.result.games").isEmpty())
				.andExpect(jsonPath("$.result.report.count").value(0))
				.andExpect(jsonPath("$.result.report.requiredCount").value(3))
				.andExpect(jsonPath("$.result.report.reportedByMe").value(false))
				.andExpect(jsonPath("$.result.report.closesAt").value(endsAt.plus(Duration.ofDays(10)).toString()));
	}

	@Test
	void letsAnyParticipantAddEditAndDeleteAGame() throws Exception {
		long matchId = finishedRanked(guest, third);

		String added = addGame(guest, matchId, game(List.of(host), List.of(guest), List.of(), 6, 4))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.code").value("COMMON201"))
				.andExpect(jsonPath("$.result.games[0].version").value(0))
				.andExpect(jsonPath("$.result.games[0].winnerUserIds").value(contains(id(host))))
				.andExpect(jsonPath("$.result.games[0].loserUserIds").value(contains(id(guest))))
				.andExpect(jsonPath("$.result.games[0].forfeitUserIds").isEmpty())
				.andExpect(jsonPath("$.result.games[0].winnerScore").value(6))
				.andExpect(jsonPath("$.result.games[0].loserScore").value(4))
				.andExpect(jsonPath("$.result.games[0].lastModifiedByUserId").value(guest.getId()))
				.andExpect(jsonPath("$.result.players[*].outcome").value(contains("WIN", "LOSS", "NO_SHOW")))
				.andExpect(jsonPath("$.result.players[*].points").value(contains(4, 1, -3)))
				.andReturn().getResponse().getContentAsString();
		long gameId = JsonPath.<Number>read(added, "$.result.games[0].gameId").longValue();

		editGame(third, matchId, gameId, 0, game(List.of(third, guest), List.of(), List.of(host), null, null))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.games.length()").value(1))
				.andExpect(jsonPath("$.result.games[0].version").value(1))
				.andExpect(jsonPath("$.result.games[0].winnerUserIds").value(containsInAnyOrder(id(guest), id(third))))
				.andExpect(jsonPath("$.result.games[0].loserUserIds").value(contains(id(host))))
				.andExpect(jsonPath("$.result.games[0].forfeitUserIds").value(contains(id(host))))
				.andExpect(jsonPath("$.result.games[0].winnerScore").value(nullValue()))
				.andExpect(jsonPath("$.result.games[0].lastModifiedByUserId").value(third.getId()))
				.andExpect(jsonPath("$.result.players[*].outcome").value(contains("FORFEIT", "WIN", "WIN")))
				.andExpect(jsonPath("$.result.players[*].points").value(contains(-3, 4, 4)));

		deleteGame(host, matchId, gameId, 1)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.games").isEmpty())
				.andExpect(jsonPath("$.result.players[*].points").value(contains(0, 0, 0)));
		assertThat(count("match_game_player", "match_game_id", gameId)).isZero();
	}

	@Test
	void raisesTheVersionWhenOnlyThePlayersChange() throws Exception {
		long matchId = finishedRanked(guest);
		long gameId = recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), null, null));

		editGame(host, matchId, gameId, 0, game(List.of(guest), List.of(host), List.of(), null, null))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.games[0].version").value(1));

		deleteGame(guest, matchId, gameId, 0).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_ALREADY_MODIFIED"));
		editGame(guest, matchId, gameId, 0, game(List.of(host), List.of(guest), List.of(), 6, 0))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("GAME_ALREADY_MODIFIED"));
		result(host, matchId)
				.andExpect(jsonPath("$.result.games[0].winnerUserIds").value(contains(id(guest))))
				.andExpect(jsonPath("$.result.games[0].winnerScore").value(nullValue()));
	}

	@Test
	void numbersTheGamesInTheOrderTheyWereAdded() throws Exception {
		long matchId = finishedRanked(guest);
		long first = recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), 6, 4));
		long second = recorded(guest, matchId, game(List.of(guest), List.of(host), List.of(), 6, 2));

		editGame(host, matchId, first, 0, game(List.of(host), List.of(guest), List.of(), 7, 5))
				.andExpect(jsonPath("$.result.games[*].gameId").value(contains((int) first, (int) second)))
				.andExpect(jsonPath("$.result.players[*].wins").value(contains(1, 1)))
				.andExpect(jsonPath("$.result.players[*].losses").value(contains(1, 1)))
				.andExpect(jsonPath("$.result.players[*].outcome").value(contains("DRAW", "DRAW")))
				.andExpect(jsonPath("$.result.players[*].points").value(contains(2, 2)));
	}

	@Test
	void letsTheOpponentWinWhenOnlyAForfeitIsSentInAMatchOfTwo() throws Exception {
		long matchId = finishedRanked(guest);

		addGame(host, matchId, Map.of("forfeitUserIds", List.of(guest.getId())))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.result.games[0].winnerUserIds").value(contains(id(host))))
				.andExpect(jsonPath("$.result.players[*].outcome").value(contains("WIN", "FORFEIT")));
	}

	@ParameterizedTest
	@CsvSource(nullValues = "nobody", value = {"nobody, guest, GAME_WINNER_REQUIRED", "host, nobody, GAME_LOSER_REQUIRED",
			"host, host, GAME_SIDE_CONFLICT", "host, outsider, PLAYER_NOT_IN_MATCH", "outsider, guest, PLAYER_NOT_IN_MATCH"})
	void rejectsAnInvalidGame(String winner, String loser, String code) throws Exception {
		long matchId = finishedRanked(guest, third);
		long gameId = recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), null, null));
		var users = Map.of("host", host, "guest", guest, "outsider", member());
		var invalid = game(winner == null ? List.of() : List.of(users.get(winner)),
				loser == null ? List.of() : List.of(users.get(loser)), List.of(), null, null);

		addGame(host, matchId, invalid).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(code));
		editGame(host, matchId, gameId, 0, invalid).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value(code));

		result(host, matchId).andExpect(jsonPath("$.result.games.length()").value(1))
				.andExpect(jsonPath("$.result.games[0].version").value(0));
	}

	@Test
	void rejectsANullPlayer() throws Exception {
		long matchId = finishedRanked(guest);

		send(HttpMethod.POST, host, matchId, "/games", "{\"winnerUserIds\":[null],\"loserUserIds\":[%d]}"
				.formatted(guest.getId())).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
	}

	@ParameterizedTest
	@CsvSource({"-1, 0", "0, -1", "100, 99", "99, 100"})
	void rejectsAScoreOutOfRange(int winnerScore, int loserScore) throws Exception {
		long matchId = finishedRanked(guest);
		long gameId = recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), null, null));
		var invalid = game(List.of(host), List.of(guest), List.of(), winnerScore, loserScore);

		addGame(host, matchId, invalid).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
		editGame(host, matchId, gameId, 0, invalid).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("COMMON400"));
	}

	@ParameterizedTest
	@CsvSource(nullValues = "null", value = {"0, 99", "99, 0", "6, null", "null, 4"})
	void keepsEachScoreAsSent(Integer winnerScore, Integer loserScore) throws Exception {
		long matchId = finishedRanked(guest);

		addGame(host, matchId, game(List.of(host), List.of(guest), List.of(), winnerScore, loserScore))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.result.games[0].winnerScore").value(winnerScore))
				.andExpect(jsonPath("$.result.games[0].loserScore").value(loserScore));
	}

	@Test
	void requiresTheVersionToEditOrDelete() throws Exception {
		long matchId = finishedRanked(guest);
		long gameId = recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), null, null));

		send(HttpMethod.PUT, host, matchId, "/games/" + gameId,
				JSON.writeValueAsString(game(List.of(guest), List.of(host), List.of(), null, null)))
				.andExpect(status().isBadRequest());
		send(HttpMethod.DELETE, host, matchId, "/games/" + gameId, null).andExpect(status().isBadRequest());

		result(host, matchId).andExpect(jsonPath("$.result.games[0].winnerUserIds").value(contains(id(host))));
	}

	@Test
	void neverTouchesAGameOfAnotherMatch() throws Exception {
		long mine = finishedRanked(guest);
		long theirs = finishedRanked(guest);
		long gameId = recorded(host, theirs, game(List.of(host), List.of(guest), List.of(), 6, 4));

		editGame(host, mine, gameId, 0, game(List.of(guest), List.of(host), List.of(), null, null))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("GAME_NOT_FOUND"));
		deleteGame(host, mine, gameId, 0)
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("GAME_NOT_FOUND"));

		result(host, theirs).andExpect(jsonPath("$.result.games[0].version").value(0))
				.andExpect(jsonPath("$.result.games[0].winnerUserIds").value(contains(id(host))));
	}

	@Test
	void letsAnotherParticipantMarkAndUnmarkAttendance() throws Exception {
		long matchId = finishedRanked(guest, third);
		recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), null, null));

		for (int i = 0; i < 2; i++) {
			attendance(HttpMethod.PUT, guest, matchId, third).andExpect(status().isOk())
					.andExpect(jsonPath("$.result.players[2].outcome").value("ATTENDED"))
					.andExpect(jsonPath("$.result.players[2].points").value(1));
		}
		for (int i = 0; i < 2; i++) {
			attendance(HttpMethod.DELETE, host, matchId, third).andExpect(status().isOk())
					.andExpect(jsonPath("$.result.players[2].outcome").value("NO_SHOW"))
					.andExpect(jsonPath("$.result.players[2].points").value(-3));
		}
	}

	@Test
	void judgesByTheGamesWhileAnAttendedPlayerIsInThem() throws Exception {
		long matchId = finishedRanked(guest, third);
		recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), null, null));
		attendance(HttpMethod.PUT, host, matchId, third);

		long gameId = recorded(host, matchId, game(List.of(host), List.of(), List.of(third), null, null));
		result(host, matchId).andExpect(jsonPath("$.result.players[2].outcome").value("FORFEIT"));

		deleteGame(host, matchId, gameId, 0).andExpect(jsonPath("$.result.players[2].outcome").value("ATTENDED"));
	}

	@Test
	void rejectsAttendanceOfOneselfOrOutsiders() throws Exception {
		long matchId = finishedRanked(guest);

		for (var method : List.of(HttpMethod.PUT, HttpMethod.DELETE)) {
			attendance(method, guest, matchId, guest).andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("ATTENDANCE_SELF_NOT_ALLOWED"));
			attendance(method, guest, matchId, third).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("PLAYER_NOT_IN_MATCH"));
		}
	}

	@Test
	void showsOnlyWinsAndLossesInAnUnrankedMatch() throws Exception {
		long matchId = finishedUnranked(guest, third);

		result(host, matchId).andExpect(jsonPath("$.result.ranked").value(false))
				.andExpect(jsonPath("$.result.players[0].points").value(nullValue()));
		addGame(host, matchId, game(List.of(host), List.of(), List.of(guest), null, null))
				.andExpect(jsonPath("$.result.players[*].outcome").value(contains("WIN", "LOSS", null)))
				.andExpect(jsonPath("$.result.players[*].points").value(contains(nullValue(), nullValue(), nullValue())));
	}

	@Test
	void opensTheResultOnlyToTheHostAndConfirmedParticipants() throws Exception {
		long matchId = finishedRanked(guest);
		long gameId = recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), null, null));

		result(host, matchId).andExpect(status().isOk());
		result(guest, matchId).andExpect(status().isOk());
		assertNotFound(third, matchId, gameId);
		assertNotFound(host, Long.MAX_VALUE, gameId);
	}

	@ParameterizedTest
	@EnumSource(value = MatchApplicationStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "CONFIRMED")
	void treatsAnApplicantWhoIsNotConfirmedAsAnOutsider(MatchApplicationStatus applicationStatus) throws Exception {
		long matchId = finishedRanked(guest);
		long gameId = recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), null, null));
		jdbc.update("update match_application set status = ?, closed_at = ? where id = ?", applicationStatus.name(),
				MatchApplicationStatus.CLOSED.contains(applicationStatus) ? Timestamp.from(endsAt) : null,
				apply(matchId, third));

		assertNotFound(third, matchId, gameId);
		result(host, matchId).andExpect(jsonPath("$.result.players[*].userId").value(contains(id(host), id(guest))))
				.andExpect(jsonPath("$.result.report.requiredCount").value(2));
	}

	@Test
	void hidesCanceledMatchesAndMatchesNobodyJoined() throws Exception {
		long canceled = finishedRanked(guest);
		jdbc.update("update match set status = 'CANCELED', cancel_reason = 'WEATHER', canceled_at = ? where id = ?",
				Timestamp.from(endsAt), canceled);
		long alone = finishedRanked();

		result(host, canceled).andExpect(status().isNotFound());
		result(guest, canceled).andExpect(status().isNotFound());
		result(host, alone).andExpect(status().isNotFound());
	}

	@ParameterizedTest
	@ValueSource(strings = {"RECRUITING", "CONFIRMED"})
	void rejectsEverythingBeforeTheMatchEnds(String matchStatus) throws Exception {
		long matchId = finishedRanked(guest);
		jdbc.update("update match set status = ? where id = ?", matchStatus, matchId);
		endAt(matchId, clock.instant().plus(Duration.ofMinutes(1)));

		for (var request : List.of(result(guest, matchId),
				addGame(guest, matchId, game(List.of(host), List.of(guest), List.of(), null, null)),
				attendance(HttpMethod.PUT, guest, matchId, host), report(guest, matchId, "RESULT_MISMATCH", null))) {
			request.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MATCH_NOT_ENDED"));
		}
	}

	@Test
	void closesTheInputAndOpensTheReportAfterSeventyTwoHours() throws Exception {
		long matchId = finishedRanked(guest, third);
		long gameId = recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), 6, 4));
		report(guest, matchId, "RESULT_MISMATCH", null).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("RESULT_NOT_CONFIRMED"));
		endAt(matchId, endsAt.minus(Duration.ofHours(72)));

		for (var request : List.of(
				addGame(host, matchId, game(List.of(host), List.of(guest), List.of(), null, null)),
				editGame(host, matchId, gameId, 0, game(List.of(guest), List.of(host), List.of(), null, null)),
				deleteGame(host, matchId, gameId, 0),
				attendance(HttpMethod.PUT, host, matchId, third),
				attendance(HttpMethod.DELETE, host, matchId, third))) {
			request.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RESULT_INPUT_CLOSED"));
		}

		report(guest, matchId, "RESULT_MISMATCH", null).andExpect(status().isCreated())
				.andExpect(jsonPath("$.code").value("COMMON201"))
				.andExpect(jsonPath("$.result.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.result.players[*].points").value(contains(4, 1, -3)))
				.andExpect(jsonPath("$.result.report.count").value(1))
				.andExpect(jsonPath("$.result.report.reportedByMe").value(true));
		result(host, matchId).andExpect(jsonPath("$.result.report.count").value(1))
				.andExpect(jsonPath("$.result.report.reportedByMe").value(false));
		report(guest, matchId, "DISHONEST_INPUT", null).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("RESULT_ALREADY_REPORTED"));
	}

	@Test
	void voidsTheResultWhenEnoughParticipantsReport() throws Exception {
		long matchId = finishedRanked(guest);
		recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), 6, 4));
		endAt(matchId, endsAt.minus(Duration.ofHours(72)));
		report(host, matchId, "OTHER", "실제로는 두 게임만 했습니다.").andExpect(status().isCreated());

		report(guest, matchId, "RESULT_MISMATCH", null).andExpect(status().isCreated())
				.andExpect(jsonPath("$.result.status").value("VOID"))
				.andExpect(jsonPath("$.result.voidReason").value("REPORTED"));

		result(host, matchId).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.status").value("VOID"))
				.andExpect(jsonPath("$.result.voidReason").value("REPORTED"))
				.andExpect(jsonPath("$.result.players[*].wins").value(contains(0, 0)))
				.andExpect(jsonPath("$.result.players[*].outcome").value(contains(nullValue(), nullValue())))
				.andExpect(jsonPath("$.result.players[*].points").value(contains(0, 0)))
				.andExpect(jsonPath("$.result.games[0].winnerScore").value(6))
				.andExpect(jsonPath("$.result.report.count").value(2));
		report(host, matchId, "RESULT_MISMATCH", null).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("RESULT_VOID"));
	}

	@ParameterizedTest
	@CsvSource(nullValues = "null", value = {"null, null, COMMON400", "UNKNOWN, null, COMMON400",
			"OTHER, null, REPORT_DETAIL_REQUIRED", "OTHER, '         아홉글자까지만쓴  ', REPORT_DETAIL_REQUIRED"})
	void rejectsAnInvalidReport(String reason, String detail, String code) throws Exception {
		long matchId = finishedRanked(guest);
		recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), null, null));
		endAt(matchId, endsAt.minus(Duration.ofHours(72)));

		report(host, matchId, reason, detail).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value(code));

		result(host, matchId).andExpect(jsonPath("$.result.report.count").value(0));
	}

	@Test
	void keepsTheMatchInTheFinishedListAfterRecordingAGame() throws Exception {
		long matchId = finishedRanked(guest);
		recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), null, null));

		mvc.perform(get("/api/v1/users/me/matches/finished").header("Authorization", bearer(guest)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[*].match.matchId").value(contains((int) matchId)));
	}

	@Test
	void requiresAuthentication() throws Exception {
		for (var request : List.of(get(path(1, "")), post(path(1, "/games")), put(path(1, "/games/1?version=0")),
				delete(path(1, "/games/1?version=0")), put(path(1, "/attendances/1")),
				delete(path(1, "/attendances/1")), post(path(1, "/reports")))) {
			mvc.perform(request).andExpect(status().isUnauthorized());
		}
	}

	@Test
	void runsTheSameNumberOfQueriesRegardlessOfTheNumberOfGames() throws Exception {
		long matchId = finishedRanked(guest, third);
		recorded(host, matchId, game(List.of(host), List.of(guest), List.of(), null, null));
		String auth = bearer(host);
		long single = countQueries(auth, matchId, 1);

		recorded(guest, matchId, game(List.of(guest), List.of(third), List.of(), null, null));
		recorded(third, matchId, game(List.of(third), List.of(host), List.of(), null, null));

		assertThat(countQueries(auth, matchId, 3)).isEqualTo(single);
	}

	private long countQueries(String auth, long matchId, int games) throws Exception {
		entityManager.flush();
		entityManager.clear();
		var statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		try {
			statistics.clear();
			mvc.perform(get(path(matchId, "")).header("Authorization", auth)).andExpect(status().isOk())
					.andExpect(jsonPath("$.result.games.length()").value(games));
			return statistics.getPrepareStatementCount();
		} finally {
			statistics.setStatisticsEnabled(false);
		}
	}

	private void assertNotFound(User user, long matchId, long gameId) throws Exception {
		var game = game(List.of(host), List.of(guest), List.of(), null, null);
		for (var request : List.of(result(user, matchId), addGame(user, matchId, game),
				editGame(user, matchId, gameId, 0, game), deleteGame(user, matchId, gameId, 0),
				attendance(HttpMethod.PUT, user, matchId, guest), attendance(HttpMethod.DELETE, user, matchId, guest),
				report(user, matchId, "RESULT_MISMATCH", null))) {
			request.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("MATCH_NOT_FOUND"));
		}
	}

	private ResultActions result(User user, long matchId) throws Exception {
		return send(HttpMethod.GET, user, matchId, "", null);
	}

	private ResultActions addGame(User user, long matchId, Object game) throws Exception {
		return send(HttpMethod.POST, user, matchId, "/games", JSON.writeValueAsString(game));
	}

	private ResultActions editGame(User user, long matchId, long gameId, long version, Object game) throws Exception {
		return send(HttpMethod.PUT, user, matchId, "/games/%d?version=%d".formatted(gameId, version),
				JSON.writeValueAsString(game));
	}

	private ResultActions deleteGame(User user, long matchId, long gameId, long version) throws Exception {
		return send(HttpMethod.DELETE, user, matchId, "/games/%d?version=%d".formatted(gameId, version), null);
	}

	private ResultActions attendance(HttpMethod method, User user, long matchId, User player) throws Exception {
		return send(method, user, matchId, "/attendances/" + player.getId(), null);
	}

	private ResultActions report(User user, long matchId, String reason, String detail) throws Exception {
		var body = JSON.createObjectNode().put("reason", reason).put("detail", detail);
		return send(HttpMethod.POST, user, matchId, "/reports", body.toString());
	}

	private ResultActions send(HttpMethod method, User user, long matchId, String subPath, String body)
			throws Exception {
		MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, path(matchId, subPath))
				.header("Authorization", bearer(user));
		return mvc.perform(body == null ? request : request.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private long recorded(User user, long matchId, Object game) throws Exception {
		String body = addGame(user, matchId, game).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.<List<Number>>read(body, "$.result.games[*].gameId").getLast().longValue();
	}

	private static GameBody game(List<User> winners, List<User> losers, List<User> forfeits, Integer winnerScore,
			Integer loserScore) {
		return new GameBody(ids(winners), ids(losers), ids(forfeits), winnerScore, loserScore);
	}

	private record GameBody(List<Long> winnerUserIds, List<Long> loserUserIds, List<Long> forfeitUserIds,
			Integer winnerScore, Integer loserScore) {
	}

	private static List<Long> ids(List<User> users) {
		return users.stream().map(User::getId).toList();
	}

	private static Integer id(User user) {
		return user.getId().intValue();
	}

	private static String path(long matchId, String subPath) {
		return "/api/v1/matches/" + matchId + "/result" + subPath;
	}

	private long finishedRanked(User... participants) {
		return finished(true, participants);
	}

	private long finishedUnranked(User... participants) {
		return finished(false, participants);
	}

	private long finished(boolean ranked, User... participants) {
		Instant startsAt = endsAt.minus(Duration.ofHours(2));
		var slot = EntityFixtures.courtSlot(court, host, UUID.randomUUID().toString().substring(0, 8), startsAt);
		entityManager.persist(slot);
		var match = Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.SINGLES))
				.maleRecruitCount(3).femaleRecruitCount(1).participationFee(10000).ranked(ranked)
				.recruitmentDeadline(startsAt.minus(Duration.ofHours(1))).build();
		entityManager.persist(match);
		for (User participant : participants) {
			jdbc.update("update match_application set status = 'CONFIRMED' where id = ?",
					apply(match.getId(), participant));
		}
		return match.getId();
	}

	private long apply(long matchId, User applicant) {
		var application = MatchApplication.create(entityManager.find(Match.class, matchId), applicant,
				endsAt.minus(Duration.ofDays(3)), endsAt.minus(Duration.ofHours(3)));
		entityManager.persist(application);
		entityManager.flush();
		return application.getId();
	}

	private void endAt(long matchId, Instant endsAt) {
		jdbc.update("update court_slot set starts_at = ?, ends_at = ? where id = (select court_slot_id from match where id = ?)",
				Timestamp.from(endsAt.minus(Duration.ofHours(2))), Timestamp.from(endsAt), matchId);
	}

	private long count(String table, String column, long id) {
		return jdbc.queryForObject("select count(*) from " + table + " where " + column + " = ?", Long.class, id);
	}

	private User member() {
		var user = EntityFixtures.user(entityManager, "결과" + UUID.randomUUID().toString().substring(0, 8), Gender.MALE);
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
