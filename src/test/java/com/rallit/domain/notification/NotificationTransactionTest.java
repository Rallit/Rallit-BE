package com.rallit.domain.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.court.repository.CourtSlotRepository;
import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.dto.request.MatchProposalCreateRequest;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchCancelReason;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.event.MatchEvent;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.service.MatchApplicationService;
import com.rallit.domain.match.service.MatchCancellationService;
import com.rallit.domain.match.service.MatchPaymentService;
import com.rallit.domain.match.service.MatchProposalService;
import com.rallit.domain.notification.repository.NotificationRepository;
import com.rallit.domain.notification.service.NotificationService;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
class NotificationTransactionTest extends IntegrationTestSupport {

	private static final int ROUNDS = 5;

	@Autowired private MatchApplicationService applications;
	@Autowired private MatchCancellationService cancellation;
	@Autowired private MatchPaymentService payments;
	@Autowired private MatchProposalService proposals;
	@Autowired private ApplicationEventPublisher events;
	@Autowired private UserRepository users;
	@Autowired private CourtRepository courts;
	@Autowired private CourtSlotRepository courtSlots;
	@Autowired private MatchRepository matches;
	@Autowired private EntityManager entityManager;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private NotificationService service;
	@Autowired private TransactionTemplate transaction;
	@MockitoSpyBean private NotificationRepository notifications;

	private Court court;
	private User host;
	private User woman;
	private User man;
	private long matchId;

	@BeforeEach
	void setUp() {
		court = courts.save(EntityFixtures.court());
		host = member(Gender.MALE);
		woman = member(Gender.FEMALE);
		man = member(Gender.MALE);
		var startsAt = Instant.now().truncatedTo(ChronoUnit.HOURS).plus(3, ChronoUnit.DAYS);
		var slot = courtSlots.save(EntityFixtures.courtSlot(court, host, "3", startsAt));
		matchId = matches.save(Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.DOUBLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(startsAt.minus(1, ChronoUnit.HOURS)).build()).getId();
	}

	@AfterEach
	void tearDown() {
		for (String table : List.of("notification", "match_proposal", "match_application")) {
			jdbc.update("delete from " + table + " where match_id = ?", matchId);
		}
		jdbc.update("delete from match where id = ?", matchId);
		jdbc.update("delete from court_slot where court_id = ?", court.getId());
		jdbc.update("delete from court where id = ?", court.getId());
		for (User user : List.of(host, woman, man)) {
			jdbc.update("delete from users where id = ?", user.getId());
		}
	}

	@Test
	void savesNeitherWhenTheNotificationFails() {
		doThrow(new DataIntegrityViolationException("알림 저장 실패")).when(notifications).saveIfAbsent(any(), any());

		assertThatThrownBy(() -> applications.apply(woman.getId(), matchId))
				.isInstanceOf(DataIntegrityViolationException.class);

		assertThat(jdbc.queryForObject("select count(*) from match_application where match_id = ?", Long.class, matchId))
				.isZero();
	}

	@Test
	void refusesEventsPublishedOutsideATransaction() {
		long applicationId = applications.apply(woman.getId(), matchId).applicationId();

		assertThatThrownBy(() -> events.publishEvent(new MatchEvent.ApplicationAccepted(applicationId)))
				.isInstanceOf(IllegalTransactionStateException.class);
	}

	@RepeatedTest(ROUNDS)
	void sendsOneCancellationWhenTheHostAndAParticipantCancelTogether() throws Exception {
		long applicationId = applications.apply(woman.getId(), matchId).applicationId();
		applications.accept(host.getId(), matchId, applicationId);
		payments.confirm(host.getId(), "127.0.0.1", applicationId);

		race(() -> applications.cancel(woman.getId(), applicationId, null),
				() -> cancellation.cancelByHost(host.getId(), matchId, new MatchCancelRequest(MatchCancelReason.WEATHER, null)));

		assertThat(types()).containsAnyOf("PARTICIPATION_CANCELED", "MATCH_CANCELED").hasSize(4);
	}

	@RepeatedTest(ROUNDS)
	void letsAMemberApplyWhileTheHostProposesTheSameMatch() throws Exception {
		race(() -> applications.apply(woman.getId(), matchId),
				() -> proposals.propose(host.getId(), new MatchProposalCreateRequest(man.getId(), matchId, null, null)));

		assertThat(types()).containsExactlyInAnyOrder("APPLICATION_RECEIVED", "PROPOSAL_RECEIVED");
	}

	@Test
	void keepsTheFirstReadTimeWhenTwoDevicesReadTogether() throws Exception {
		applications.apply(woman.getId(), matchId);
		long id = jdbc.queryForObject("select id from notification where match_id = ?", Long.class, matchId);

		try (var executor = Executors.newSingleThreadExecutor()) {
			var firstReadAt = new AtomicReference<Timestamp>();
			var second = transaction.execute(status -> {
				service.read(host.getId(), id);
				entityManager.flush();
				firstReadAt.set(readAt(id));
				var waiting = executor.submit(() -> service.read(host.getId(), id));
				assertThatThrownBy(() -> waiting.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				return waiting;
			});
			second.get(10, TimeUnit.SECONDS);

			assertThat(readAt(id)).isNotNull().isEqualTo(firstReadAt.get());
		}
	}

	private Timestamp readAt(long id) {
		return jdbc.queryForObject("select read_at from notification where id = ?", Timestamp.class, id);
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

	private List<String> types() {
		return jdbc.queryForList("select type from notification where match_id = ? order by id", String.class, matchId);
	}

	private User member(Gender gender) {
		return users.save(EntityFixtures.user(entityManager, "알림" + UUID.randomUUID().toString().substring(0, 8), gender));
	}
}
