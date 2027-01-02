package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.dto.request.MatchGameRequest;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchResultStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.enums.PastMatchFilter;
import com.rallit.domain.match.service.MatchCompletion;
import com.rallit.domain.match.service.MatchCompletionJob;
import com.rallit.domain.match.service.MatchDiscoveryService;
import com.rallit.domain.match.service.MatchResultConfirmationJob;
import com.rallit.domain.match.service.MatchResultService;
import com.rallit.domain.match.service.PlayedMatchService;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@Transactional
class MatchCompletionIntegrationTest extends IntegrationTestSupport {

	private static final Instant STARTS_AT = Instant.parse("2026-12-31T05:00:00Z");
	private static final Instant ENDS_AT = STARTS_AT.plus(Duration.ofHours(2));

	@Autowired private MatchCompletionJob job;
	@Autowired private MatchCompletion completion;
	@Autowired private MatchDiscoveryService discovery;
	@Autowired private PlayedMatchService playedMatches;
	@Autowired private MatchResultService results;
	@Autowired private MatchResultConfirmationJob resultConfirmationJob;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@MockitoBean private Clock clock;

	private Court court;
	private User host;
	private User guest;

	@BeforeEach
	void setUp() {
		at(STARTS_AT);
		court = Court.builder().name("완료 테스트 코트").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		host = member();
		guest = member();
	}

	@Test
	void completesAConfirmedMatchOnceItEnds() {
		long matchId = match(MatchStatus.CONFIRMED, guest);

		runAt(ENDS_AT.minusNanos(1000));
		assertThat(find(matchId).getStatus()).isEqualTo(MatchStatus.CONFIRMED);
		assertThat(find(matchId).getCompletedAt()).isNull();

		runAt(ENDS_AT);
		runAt(ENDS_AT.plus(Duration.ofMinutes(1)));
		assertThat(find(matchId).getStatus()).isEqualTo(MatchStatus.COMPLETED);
		assertThat(find(matchId).getCompletedAt()).isEqualTo(ENDS_AT);
		assertThat(completion.findDueMatchIds()).isEmpty();
	}

	@ParameterizedTest
	@EnumSource(value = MatchStatus.class, names = {"RECRUITING", "CANCELED"})
	void leavesMatchesThatAreNotConfirmed(MatchStatus status) {
		long matchId = match(status, guest);

		runAt(ENDS_AT);
		completion.complete(matchId);

		assertThat(find(matchId).getStatus()).isEqualTo(status);
		assertThat(find(matchId).getCompletedAt()).isNull();
	}

	@Test
	void completesAMatchWithoutConfirmedParticipantsButKeepsItOutOfPlayedMatches() {
		long matchId = match(MatchStatus.CONFIRMED);

		runAt(ENDS_AT);

		assertThat(find(matchId).getStatus()).isEqualTo(MatchStatus.COMPLETED);
		assertThat(playedMatches.finished(host.getId(), 0, 20).items()).isEmpty();
		at(ENDS_AT.plus(Match.RESULT_CONFIRM_PERIOD));
		assertThat(playedMatches.past(host.getId(), PastMatchFilter.COMPLETED, 0, 20).items()).isEmpty();
	}

	@Test
	void keepsACompletedMatchInTheListsAndConfirmsItsResult() {
		long matchId = match(MatchStatus.CONFIRMED, guest);

		runAt(ENDS_AT);

		assertThat(discovery.hostedByMe(host.getId(), List.of(MatchStatus.CONFIRMED), null, 0, 20).items())
				.extracting(item -> item.match().matchId(), item -> item.match().matchStatus())
				.containsExactly(tuple(matchId, MatchStatus.COMPLETED));
		for (User player : List.of(host, guest)) {
			assertThat(discovery.detail(matchId, player.getId()).matchStatus()).isEqualTo(MatchStatus.COMPLETED);
			assertThat(playedMatches.finished(player.getId(), 0, 20).items())
					.extracting(item -> item.match().matchId()).containsExactly(matchId);
		}
		results.addGame(guest.getId(), matchId,
				new MatchGameRequest(Set.of(host.getId()), Set.of(guest.getId()), Set.of(), null, null));

		at(ENDS_AT.plus(Match.RESULT_CONFIRM_PERIOD));
		resultConfirmationJob.run();
		assertThat(jdbc.queryForObject("select count(*) from match_result where match_id = ?", Long.class, matchId))
				.isEqualTo(1L);
		assertThat(results.find(host.getId(), matchId).status()).isEqualTo(MatchResultStatus.CONFIRMED);
		assertThat(find(matchId).getStatus()).isEqualTo(MatchStatus.COMPLETED);
		for (User player : List.of(host, guest)) {
			assertThat(playedMatches.past(player.getId(), PastMatchFilter.COMPLETED, 0, 20).items())
					.extracting(item -> item.match().matchId()).containsExactly(matchId);
		}
	}

	private void runAt(Instant now) {
		at(now);
		job.run();
		entityManager.flush();
		entityManager.clear();
	}

	private void at(Instant now) {
		when(clock.instant()).thenReturn(now);
		entityManager.flush();
		entityManager.clear();
	}

	private Match find(long matchId) {
		return entityManager.find(Match.class, matchId);
	}

	private long match(MatchStatus status, User... participants) {
		var slot = EntityFixtures.courtSlot(court, host, UUID.randomUUID().toString().substring(0, 8), STARTS_AT);
		entityManager.persist(slot);
		var match = Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.DOUBLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(STARTS_AT.minus(Duration.ofHours(2))).build();
		entityManager.persist(match);
		for (User participant : participants) {
			var application = MatchApplication.create(match, participant, STARTS_AT.minus(Duration.ofDays(1)),
					STARTS_AT.minus(Duration.ofHours(2)));
			EntityFixtures.confirm(application, STARTS_AT.minus(Duration.ofHours(5)));
			entityManager.persist(application);
		}
		entityManager.flush();
		jdbc.update("update match set status = ? where id = ?", status.name(), match.getId());
		entityManager.clear();
		return match.getId();
	}

	private User member() {
		var user = EntityFixtures.user(entityManager, "완료" + UUID.randomUUID().toString().substring(0, 8), Gender.MALE);
		entityManager.persist(user);
		return user;
	}
}
