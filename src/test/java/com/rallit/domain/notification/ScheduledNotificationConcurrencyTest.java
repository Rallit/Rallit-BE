package com.rallit.domain.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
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
import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchCancelReason;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.service.MatchCancellationService;
import com.rallit.domain.match.service.MatchProposalService;
import com.rallit.domain.notification.repository.NotificationRepository;
import com.rallit.domain.notification.service.ScheduledNotificationJob;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
class ScheduledNotificationConcurrencyTest extends IntegrationTestSupport {

	private static final int ROUNDS = 5;
	private static final Instant OPENED_AT = Instant.parse("2026-12-20T03:00:00Z");
	private static final Instant EVENING_BEFORE = Instant.parse("2026-12-22T09:00:00Z");
	private static final Instant STARTS_AT = Instant.parse("2026-12-23T05:00:00Z");

	@Autowired private ScheduledNotificationJob job;
	@Autowired private MatchCancellationService cancellation;
	@Autowired private UserRepository users;
	@Autowired private CourtRepository courts;
	@Autowired private CourtSlotRepository courtSlots;
	@Autowired private MatchRepository matches;
	@Autowired private MatchApplicationRepository applications;
	@Autowired private MatchProposalRepository matchProposals;
	@Autowired private MatchProposalService proposals;
	@Autowired private EntityManager entityManager;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private TransactionTemplate transaction;
	@MockitoSpyBean private NotificationRepository notifications;
	@MockitoBean private Clock clock;

	private final List<Long> matchIds = new ArrayList<>();
	private final List<User> members = new ArrayList<>();
	private Court court;
	private User host;
	private User member;
	private long matchId;

	@BeforeEach
	void setUp() {
		when(clock.instant()).thenReturn(OPENED_AT);
		court = courts.save(EntityFixtures.court());
		host = member(Gender.MALE);
		member = member(Gender.FEMALE);
		matchId = openWithParticipant("1");
		when(clock.instant()).thenReturn(EVENING_BEFORE);
	}

	@AfterEach
	void tearDown() {
		for (Long id : matchIds) {
			for (String table : List.of("notification", "match_proposal", "match_application")) {
				jdbc.update("delete from " + table + " where match_id = ?", id);
			}
			jdbc.update("delete from match where id = ?", id);
		}
		jdbc.update("delete from court_slot where court_id = ?", court.getId());
		jdbc.update("delete from court where id = ?", court.getId());
		for (User user : members) {
			jdbc.update("delete from users where id = ?", user.getId());
		}
	}

	@RepeatedTest(ROUNDS)
	void savesOneReminderPerMemberWhenTwoServersRunTogether() throws Exception {
		race(() -> run(job::run), () -> run(job::run));

		assertThat(types(matchId)).containsExactly("MATCH_REMINDER", "MATCH_REMINDER");
		assertThat(jdbc.queryForList("select recipient_user_id from notification where match_id = ?", Long.class, matchId))
				.containsExactlyInAnyOrder(host.getId(), member.getId());
	}

	@RepeatedTest(ROUNDS)
	void neverRemindsAfterTheHostCanceled() throws Exception {
		race(() -> run(job::run), this::cancel);

		assertThat(types(matchId)).isIn(List.of("MATCH_CANCELED"),
				List.of("MATCH_REMINDER", "MATCH_REMINDER", "MATCH_CANCELED"));
	}

	@Test
	void checksTheMatchAgainAfterWaitingForACancellation() throws Exception {
		try (var executor = Executors.newSingleThreadExecutor()) {
			transaction.execute(status -> {
				cancel();
				entityManager.flush();
				var waiting = executor.submit(job::run);
				assertThatThrownBy(() -> waiting.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				return waiting;
			}).get(10, TimeUnit.SECONDS);
		}

		assertThat(types(matchId)).containsExactly("MATCH_CANCELED");
	}

	@Test
	void waitsForARejectionSentJustBeforeTheDeadline() throws Exception {
		var man = member(Gender.MALE);
		long proposalId = matchProposals.save(MatchProposal.create(matches.getReferenceById(matchId), man, null,
				EVENING_BEFORE.plusSeconds(60))).getId();

		try (var executor = Executors.newSingleThreadExecutor()) {
			transaction.execute(status -> {
				proposals.reject(man.getId(), proposalId);
				entityManager.flush();
				when(clock.instant()).thenReturn(EVENING_BEFORE.plusSeconds(60));
				var waiting = executor.submit(job::run);
				assertThatThrownBy(() -> waiting.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				return waiting;
			}).get(10, TimeUnit.SECONDS);
		}

		assertThat(types(matchId)).contains("PROPOSAL_REJECTED").doesNotContain("PROPOSAL_EXPIRED");
	}

	@Test
	void savesTheOtherMatchesWhenOneFailsAndTriesItAgainNextTime() {
		long other = openWithParticipant("2");
		doThrow(new DataIntegrityViolationException("알림 저장 실패")).when(notifications)
				.saveIfAbsent(argThat(saving -> saving != null && saving.getMatch().getId().equals(matchId)
						&& saving.getRecipient().getId().equals(member.getId())), any());

		job.run();
		assertThat(types(matchId)).isEmpty();
		assertThat(types(other)).hasSize(2);

		reset(notifications);
		job.run();
		assertThat(types(matchId)).hasSize(2);
		assertThat(types(other)).hasSize(2);
	}

	private Object cancel() {
		return cancellation.cancelByHost(host.getId(), matchId, new MatchCancelRequest(MatchCancelReason.WEATHER, null));
	}

	private static Object run(Runnable task) {
		task.run();
		return null;
	}

	private static void race(Callable<?> first, Callable<?> second) throws Exception {
		var barrier = new CyclicBarrier(2);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var calls = List.of(first, second).stream().map(call -> (Callable<Object>) () -> {
				barrier.await();
				return call.call();
			}).toList();
			for (var result : executor.invokeAll(calls, 30, TimeUnit.SECONDS)) {
				result.get();
			}
		}
	}

	private List<String> types(long matchId) {
		return jdbc.queryForList("select type from notification where match_id = ? order by id", String.class, matchId);
	}

	private long openWithParticipant(String courtNumber) {
		var slot = courtSlots.save(EntityFixtures.courtSlot(court, host, courtNumber, STARTS_AT));
		var match = matches.save(Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.DOUBLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(STARTS_AT.minus(Duration.ofHours(1))).build());
		matchIds.add(match.getId());
		var application = MatchApplication.create(match, member, OPENED_AT);
		application.accept(OPENED_AT);
		applications.save(application);
		return match.getId();
	}

	private User member(Gender gender) {
		var user = users.save(
				EntityFixtures.user(entityManager, "예약" + UUID.randomUUID().toString().substring(0, 8), gender));
		members.add(user);
		return user;
	}
}
