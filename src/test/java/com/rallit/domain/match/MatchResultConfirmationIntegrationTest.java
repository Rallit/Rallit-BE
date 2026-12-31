package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.dto.request.MatchGameRequest;
import com.rallit.domain.match.dto.request.MatchResultReportRequest;
import com.rallit.domain.match.dto.response.MatchResultResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchResultReportReason;
import com.rallit.domain.match.enums.MatchResultStatus;
import com.rallit.domain.match.enums.MatchResultVoidReason;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.service.MatchResultConfirmation;
import com.rallit.domain.match.service.MatchResultConfirmationJob;
import com.rallit.domain.match.service.MatchResultService;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@Transactional
class MatchResultConfirmationIntegrationTest extends IntegrationTestSupport {

	private static final Instant ENDS_AT = Instant.parse("2026-12-31T08:00:00Z");
	private static final Instant CONFIRM_AT = ENDS_AT.plus(Duration.ofHours(72));
	private static final Instant REPORT_CLOSES_AT = CONFIRM_AT.plus(Duration.ofDays(7));
	private static final Duration MICROSECOND = Duration.ofNanos(1000);

	@Autowired private MatchResultService results;
	@Autowired private MatchResultConfirmation confirmation;
	@Autowired private MatchResultConfirmationJob job;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@MockitoBean private Clock clock;

	private Court court;
	private User host;
	private User guest;
	private User third;

	@BeforeEach
	void setUp() {
		at(ENDS_AT);
		court = Court.builder().name("확정 테스트 코트").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		host = member();
		guest = member();
		third = member();
	}

	@Test
	void opensExactlyWhenTheMatchEnds() {
		long matchId = finishedRanked(guest);

		at(ENDS_AT.minus(MICROSECOND));
		assertRejected(() -> results.find(host.getId(), matchId), "MATCH_NOT_ENDED");

		at(ENDS_AT);
		assertThat(results.find(host.getId(), matchId).status()).isEqualTo(MatchResultStatus.OPEN);
	}

	@Test
	void closesTheInputExactlyAfterSeventyTwoHours() {
		long matchId = finishedRanked(guest);

		at(CONFIRM_AT.minus(MICROSECOND));
		assertThat(win(matchId, host, guest).status()).isEqualTo(MatchResultStatus.OPEN);
		assertRejected(() -> report(matchId, host), "RESULT_NOT_CONFIRMED");

		at(CONFIRM_AT);
		assertRejected(() -> win(matchId, host, guest), "RESULT_INPUT_CLOSED");
		assertThat(results.find(host.getId(), matchId).status()).isEqualTo(MatchResultStatus.CONFIRMED);
	}

	@Test
	void savesTheResultOfEachPlayerOnlyOnce() {
		long matchId = finishedRanked(guest, third);
		win(matchId, host, guest);
		win(matchId, host, third);
		win(matchId, guest, host);

		at(CONFIRM_AT.minus(MICROSECOND));
		job.run();
		assertThat(savedResults(matchId)).isEmpty();

		at(CONFIRM_AT.plus(Duration.ofMinutes(3)));
		job.run();
		job.run();

		assertThat(savedResults(matchId)).containsExactly(result(CONFIRM_AT, null));
		assertThat(savedPlayers(matchId)).containsExactly(player(host, 2, 1, "WIN", 4), player(guest, 1, 1, "DRAW", 2),
				player(third, 0, 1, "LOSS", 1));
		assertThat(confirmation.findDueMatchIds()).isEmpty();
	}

	@Test
	void savesNoPointsForAnUnrankedMatch() {
		long matchId = finishedUnranked(guest, third);
		win(matchId, host, guest);

		at(CONFIRM_AT);
		job.run();

		assertThat(savedPlayers(matchId)).containsExactly(player(host, 1, 0, "WIN", null),
				player(guest, 0, 1, "LOSS", null));
	}

	@Test
	void voidsAMatchWithoutGames() {
		long matchId = finishedRanked(guest, third);
		win(matchId, host, guest);
		var game = results.find(host.getId(), matchId).games().getFirst();
		results.markAttendance(host.getId(), matchId, third.getId());
		results.deleteGame(host.getId(), matchId, game.gameId(), game.version());

		at(CONFIRM_AT);
		var before = results.find(host.getId(), matchId);
		job.run();
		at(CONFIRM_AT);

		assertThat(savedResults(matchId)).containsExactly(result(CONFIRM_AT, "NO_GAMES"));
		assertThat(savedPlayers(matchId)).isEmpty();
		assertThat(before).isEqualTo(results.find(host.getId(), matchId));
		assertThat(before.voidReason()).isEqualTo(MatchResultVoidReason.NO_GAMES);
		assertThat(before.players()).allSatisfy(player -> {
			assertThat(player.outcome()).isNull();
			assertThat(player.points()).isZero();
		});
		assertRejected(() -> report(matchId, host), "RESULT_VOID");
	}

	@Test
	void showsTheSameResultBeforeAndAfterALateConfirmation() {
		long matchId = finishedRanked(guest, third);
		win(matchId, host, guest);
		results.markAttendance(host.getId(), matchId, third.getId());

		at(CONFIRM_AT.plus(Duration.ofHours(1)));
		var before = results.find(guest.getId(), matchId);
		assertThat(savedResults(matchId)).isEmpty();
		job.run();
		at(CONFIRM_AT.plus(Duration.ofHours(1)));

		assertThat(savedPlayers(matchId)).contains(player(third, 0, 0, "ATTENDED", 1));
		assertThat(results.find(guest.getId(), matchId)).isEqualTo(before);
		assertThat(before.status()).isEqualTo(MatchResultStatus.CONFIRMED);
	}

	@Test
	void confirmsFirstWhenAReportComesBeforeTheJob() {
		long matchId = finishedRanked(guest, third);
		win(matchId, host, guest);

		at(CONFIRM_AT);
		report(matchId, guest);

		assertThat(savedResults(matchId)).containsExactly(result(CONFIRM_AT, null));
		assertThat(savedPlayers(matchId)).hasSize(3);
		job.run();
		assertThat(savedResults(matchId)).hasSize(1);
	}

	@Test
	void neverRestoresAResultVoidedBeforeTheJob() {
		long matchId = finishedRanked(guest);
		win(matchId, host, guest);

		at(CONFIRM_AT);
		report(matchId, guest);
		report(matchId, host);
		at(CONFIRM_AT);
		confirmation.confirm(matchId);

		assertThat(savedResults(matchId)).containsExactly(result(CONFIRM_AT, "REPORTED"));
		assertThat(savedPlayers(matchId)).isEmpty();
		assertThat(results.find(host.getId(), matchId).voidReason()).isEqualTo(MatchResultVoidReason.REPORTED);
	}

	@ParameterizedTest
	@CsvSource({"1, 2", "2, 3", "3, 3", "4, 4", "5, 5"})
	void voidsTheResultAtThreeQuartersOfTheParticipants(int guests, int required) {
		User[] joined = IntStream.range(0, guests).mapToObj(index -> member()).toArray(User[]::new);
		long matchId = finishedRanked(joined);
		win(matchId, host, joined[0]);
		at(CONFIRM_AT);
		job.run();
		at(CONFIRM_AT);
		report(matchId, host);

		for (int count = 2; count <= required; count++) {
			assertThat(results.find(host.getId(), matchId).status()).isEqualTo(MatchResultStatus.CONFIRMED);
			var response = report(matchId, joined[count - 2]);
			assertThat(response.report().count()).isEqualTo(count);
			assertThat(response.report().requiredCount()).isEqualTo(required);
		}

		assertThat(results.find(host.getId(), matchId).status()).isEqualTo(MatchResultStatus.VOID);
		assertThat(savedPlayers(matchId)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void closesTheReportExactlySevenDaysAfterTheConfirmation(boolean confirmed) {
		long matchId = finishedRanked(guest, third);
		win(matchId, host, guest);
		if (confirmed) {
			at(CONFIRM_AT);
			job.run();
		}

		at(REPORT_CLOSES_AT.minus(MICROSECOND));
		assertThat(report(matchId, host).report().count()).isEqualTo(1);

		at(REPORT_CLOSES_AT);
		assertRejected(() -> report(matchId, guest), "REPORT_CLOSED");
		assertRejected(() -> report(matchId, host), "REPORT_CLOSED");
	}

	@Test
	void skipsCanceledMatchesAndMatchesNobodyJoined() {
		long canceled = finishedRanked(guest);
		jdbc.update("update match set status = 'CANCELED', cancel_reason = 'WEATHER', canceled_at = ? where id = ?",
				Timestamp.from(ENDS_AT), canceled);
		long alone = finishedRanked();
		entityManager.persist(MatchApplication.create(entityManager.find(Match.class, alone), guest,
				ENDS_AT.minus(Duration.ofDays(1)), ENDS_AT.minus(Duration.ofHours(3))));

		at(CONFIRM_AT);

		assertThat(confirmation.findDueMatchIds()).doesNotContain(canceled, alone);
	}

	private MatchResultResponse win(long matchId, User winner, User loser) {
		return results.addGame(winner.getId(), matchId,
				new MatchGameRequest(Set.of(winner.getId()), Set.of(loser.getId()), Set.of(), null, null));
	}

	private MatchResultResponse report(long matchId, User reporter) {
		return results.report(reporter.getId(), matchId,
				new MatchResultReportRequest(MatchResultReportReason.RESULT_MISMATCH, null));
	}

	private static void assertRejected(ThrowingCallable action, String code) {
		assertThatThrownBy(action).isInstanceOfSatisfying(GeneralException.class,
				failure -> assertThat(failure.getErrorReason().getCode()).isEqualTo(code));
	}

	private List<Map<String, Object>> savedResults(long matchId) {
		entityManager.flush();
		return jdbc.query("select confirmed_at, void_reason from match_result where match_id = ?",
				(row, index) -> result(row.getTimestamp("confirmed_at").toInstant(), row.getString("void_reason")),
				matchId);
	}

	private List<SavedPlayer> savedPlayers(long matchId) {
		entityManager.flush();
		return jdbc.query("""
				select p.* from match_result_player p join match_result r on r.id = p.match_result_id
				where r.match_id = ? order by p.user_id
				""", (row, index) -> new SavedPlayer(row.getLong("user_id"), row.getInt("wins"), row.getInt("losses"),
				row.getString("outcome"), row.getObject("points", Integer.class)), matchId);
	}

	private static Map<String, Object> result(Instant confirmedAt, String voidReason) {
		return voidReason == null ? Map.of("confirmedAt", confirmedAt)
				: Map.of("confirmedAt", confirmedAt, "voidReason", voidReason);
	}

	private static SavedPlayer player(User user, int wins, int losses, String outcome, Integer points) {
		return new SavedPlayer(user.getId(), wins, losses, outcome, points);
	}

	private record SavedPlayer(long userId, int wins, int losses, String outcome, Integer points) {
	}

	private void at(Instant now) {
		when(clock.instant()).thenReturn(now);
		entityManager.flush();
		entityManager.clear();
	}

	private long finishedRanked(User... participants) {
		return finished(true, participants);
	}

	private long finishedUnranked(User... participants) {
		return finished(false, participants);
	}

	private long finished(boolean ranked, User... participants) {
		Instant startsAt = ENDS_AT.minus(Duration.ofHours(2));
		var slot = EntityFixtures.courtSlot(court, host, UUID.randomUUID().toString().substring(0, 8), startsAt);
		entityManager.persist(slot);
		var match = Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.DOUBLES))
				.maleRecruitCount(4).femaleRecruitCount(1).participationFee(10000).ranked(ranked)
				.recruitmentDeadline(startsAt.minus(Duration.ofHours(2))).build();
		entityManager.persist(match);
		for (User participant : participants) {
			var application = MatchApplication.create(match, participant, startsAt.minus(Duration.ofDays(1)),
					startsAt.minus(Duration.ofHours(2)));
			EntityFixtures.confirm(application, startsAt.minus(Duration.ofHours(5)));
			entityManager.persist(application);
		}
		entityManager.flush();
		return match.getId();
	}

	private User member() {
		var user = EntityFixtures.user(entityManager, "확정" + UUID.randomUUID().toString().substring(0, 8), Gender.MALE);
		entityManager.persist(user);
		return user;
	}
}
