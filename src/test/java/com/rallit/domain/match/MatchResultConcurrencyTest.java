package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.court.repository.CourtSlotRepository;
import com.rallit.domain.match.dto.request.MatchGameRequest;
import com.rallit.domain.match.dto.request.MatchResultReportRequest;
import com.rallit.domain.match.dto.response.MatchResultResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchResultReportReason;
import com.rallit.domain.match.enums.MatchResultStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.service.MatchResultConfirmation;
import com.rallit.domain.match.service.MatchResultService;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
class MatchResultConcurrencyTest extends IntegrationTestSupport {

	private static final int ROUNDS = 5;
	private static final Instant ENDS_AT = Instant.parse("2026-12-31T08:00:00Z");
	private static final Instant CONFIRM_AT = ENDS_AT.plus(Duration.ofHours(72));

	@Autowired private MatchResultService results;
	@Autowired private MatchResultConfirmation confirmation;
	@Autowired private UserRepository users;
	@Autowired private CourtRepository courts;
	@Autowired private CourtSlotRepository courtSlots;
	@Autowired private MatchRepository matches;
	@Autowired private MatchApplicationRepository applications;
	@Autowired private EntityManager entityManager;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private TransactionTemplate transaction;
	@MockitoBean private Clock clock;

	private final List<User> members = new ArrayList<>();
	private Court court;
	private User host;
	private User guest;
	private long matchId;

	@BeforeEach
	void setUp() {
		when(clock.instant()).thenReturn(ENDS_AT);
		court = courts.save(EntityFixtures.court());
		host = member();
		guest = member();
		matchId = finished(guest, member(), member());
	}

	@AfterEach
	void tearDown() {
		jdbc.update("delete from match_result_report where match_id = ?", matchId);
		jdbc.update("delete from match_result_player where match_result_id in (select id from match_result where match_id = ?)", matchId);
		jdbc.update("delete from match_result where match_id = ?", matchId);
		jdbc.update("delete from match_game_player where match_game_id in (select id from match_game where match_id = ?)", matchId);
		jdbc.update("delete from match_game where match_id = ?", matchId);
		jdbc.update("delete from match_application where match_id = ?", matchId);
		jdbc.update("delete from match where id = ?", matchId);
		jdbc.update("delete from court_slot where court_id = ?", court.getId());
		jdbc.update("delete from court where id = ?", court.getId());
		members.forEach(user -> jdbc.update("delete from users where id = ?", user.getId()));
	}

	@RepeatedTest(ROUNDS)
	void savesOnlyOneOfTwoEditsMadeOnTheSameScreen() throws Exception {
		long gameId = add(host, guest);

		assertThat(race(() -> edit(host, gameId, 1), () -> edit(guest, gameId, 2)))
				.containsExactlyInAnyOrder("DONE", "GAME_ALREADY_MODIFIED");

		assertThat(jdbc.queryForObject("select version from match_game where id = ?", Long.class, gameId)).isEqualTo(1);
	}

	@RepeatedTest(ROUNDS)
	void neverDeletesAGameEditedAtTheSameTime() throws Exception {
		long gameId = add(host, guest);

		assertThat(race(() -> edit(host, gameId, 1), () -> delete(guest, gameId))).isIn(
				List.of("DONE", "GAME_ALREADY_MODIFIED"), List.of("GAME_NOT_FOUND", "DONE"));
	}

	@RepeatedTest(ROUNDS)
	void keepsBothGamesAddedAtTheSameTime() throws Exception {
		assertThat(race(() -> attempt(() -> add(host, guest)), () -> attempt(() -> add(guest, host))))
				.containsExactly("DONE", "DONE");

		assertThat(results.find(host.getId(), matchId).games()).hasSize(2);
	}

	@RepeatedTest(ROUNDS)
	void confirmsOnceWhenTheJobAndAReportRunTogether() throws Exception {
		add(host, guest);
		when(clock.instant()).thenReturn(CONFIRM_AT);

		assertThat(race(() -> attempt(() -> confirmation.confirm(matchId)), () -> report(host)))
				.containsExactly("DONE", "DONE");

		assertThat(count("match_result")).isEqualTo(1);
		assertThat(count("match_result_report")).isEqualTo(1);
	}

	@RepeatedTest(ROUNDS)
	void countsOnlyOneReportOfTheSameMember() throws Exception {
		add(host, guest);
		when(clock.instant()).thenReturn(CONFIRM_AT);

		assertThat(race(() -> report(host), () -> report(host)))
				.containsExactlyInAnyOrder("DONE", "RESULT_ALREADY_REPORTED");

		assertThat(count("match_result_report")).isEqualTo(1);
	}

	@RepeatedTest(ROUNDS)
	void voidsOnceWhenTheLastTwoReportsArriveTogether() throws Exception {
		add(host, guest);
		when(clock.instant()).thenReturn(CONFIRM_AT);
		report(host);
		report(guest);

		assertThat(race(() -> report(members.get(2)), () -> report(members.get(3))))
				.containsExactlyInAnyOrder("DONE", "RESULT_VOID");

		assertThat(count("match_result_report")).isEqualTo(3);
		assertThat(results.find(host.getId(), matchId).status()).isEqualTo(MatchResultStatus.VOID);
	}

	@Test
	void rejectsAnInputThatWaitedPastTheDeadline() throws Exception {
		when(clock.instant()).thenReturn(CONFIRM_AT.minusSeconds(1));

		String waited = whileLocked(() -> when(clock.instant()).thenReturn(CONFIRM_AT),
				() -> attempt(() -> add(host, guest)));

		assertThat(waited).isEqualTo("RESULT_INPUT_CLOSED");
		assertThat(count("match_game")).isZero();
	}

	@Test
	void waitsForTheLastInputBeforeShowingTheConfirmedResult() throws Exception {
		when(clock.instant()).thenReturn(CONFIRM_AT.minusSeconds(1));

		MatchResultResponse shown = whileLocked(() -> {
			add(host, guest);
			when(clock.instant()).thenReturn(CONFIRM_AT);
		}, () -> results.find(guest.getId(), matchId));

		assertThat(shown.status()).isEqualTo(MatchResultStatus.CONFIRMED);
		assertThat(shown.games()).hasSize(1);
	}

	private <T> T whileLocked(Runnable first, Callable<T> second) throws Exception {
		try (var executor = Executors.newSingleThreadExecutor()) {
			return transaction.execute(status -> {
				matches.findByIdForUpdate(matchId);
				first.run();
				entityManager.flush();
				var waiting = executor.submit(second);
				assertThatThrownBy(() -> waiting.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				return waiting;
			}).get(10, TimeUnit.SECONDS);
		}
	}

	private static List<String> race(Callable<String> first, Callable<String> second) throws Exception {
		var barrier = new CyclicBarrier(2);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var calls = List.of(first, second).stream().map(call -> (Callable<String>) () -> {
				barrier.await();
				return call.call();
			}).toList();
			var outcomes = new ArrayList<String>();
			for (var outcome : executor.invokeAll(calls, 30, TimeUnit.SECONDS)) {
				outcomes.add(outcome.get());
			}
			return outcomes;
		}
	}

	private static String attempt(Runnable action) {
		try {
			action.run();
			return "DONE";
		} catch (GeneralException failure) {
			return failure.getErrorReason().getCode();
		}
	}

	private long add(User winner, User loser) {
		return results.addGame(winner.getId(), matchId, game(winner, loser, null)).games().getLast().gameId();
	}

	private String edit(User editor, long gameId, int score) {
		return attempt(() -> results.editGame(editor.getId(), matchId, gameId, 0, game(host, guest, score)));
	}

	private String delete(User user, long gameId) {
		return attempt(() -> results.deleteGame(user.getId(), matchId, gameId, 0));
	}

	private String report(User reporter) {
		return attempt(() -> results.report(reporter.getId(), matchId,
				new MatchResultReportRequest(MatchResultReportReason.RESULT_MISMATCH, null)));
	}

	private static MatchGameRequest game(User winner, User loser, Integer loserScore) {
		return new MatchGameRequest(Set.of(winner.getId()), Set.of(loser.getId()), Set.of(),
				loserScore == null ? null : 6, loserScore);
	}

	private long count(String table) {
		return jdbc.queryForObject("select count(*) from " + table + " where match_id = ?", Long.class, matchId);
	}

	private long finished(User... participants) {
		Instant startsAt = ENDS_AT.minus(Duration.ofHours(2));
		var slot = courtSlots.save(EntityFixtures.courtSlot(court, host, "1", startsAt));
		var match = matches.save(Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.DOUBLES))
				.maleRecruitCount(3).femaleRecruitCount(1).participationFee(10000).ranked(true)
				.recruitmentDeadline(startsAt.minus(Duration.ofHours(1))).build());
		for (User participant : participants) {
			var application = MatchApplication.create(match, participant, startsAt.minus(Duration.ofDays(1)),
					startsAt.minus(Duration.ofHours(1)));
			EntityFixtures.confirm(application, startsAt.minus(Duration.ofHours(5)));
			applications.save(application);
		}
		return match.getId();
	}

	private User member() {
		var user = users.save(EntityFixtures.user(entityManager,
				"동시" + UUID.randomUUID().toString().substring(0, 8), Gender.MALE));
		members.add(user);
		return user;
	}
}
