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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.court.repository.CourtSlotRepository;
import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.dto.request.MatchGameRequest;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchCancelReason;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.service.MatchApplicationService;
import com.rallit.domain.match.service.MatchCancellationService;
import com.rallit.domain.match.service.MatchFinalDeadlineFollowUpJob;
import com.rallit.domain.match.service.MatchProposalService;
import com.rallit.domain.match.service.MatchResultService;
import com.rallit.domain.notification.repository.NotificationRepository;
import com.rallit.domain.notification.repository.PushSubscriptionRepository;
import com.rallit.domain.notification.service.ScheduledNotificationJob;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.config.TimeConfig;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@ExtendWith(OutputCaptureExtension.class)
class ScheduledNotificationTransactionTest extends IntegrationTestSupport {

	private static final int ROUNDS = 5;
	private static final FakePushService.VapidKeyPair KEYS = FakePushService.vapidKeys();
	private static final Instant OPENED_AT = Instant.parse("2026-12-20T03:00:00Z");
	private static final Instant EVENING_BEFORE = Instant.parse("2026-12-22T09:00:00Z");
	private static final Instant STARTS_AT = Instant.parse("2026-12-23T05:00:00Z");
	private static final Instant RESULT_CONFIRM_AT = STARTS_AT.plus(Duration.ofHours(2 + 72));

	@Autowired private ScheduledNotificationJob job;
	@Autowired private MatchFinalDeadlineFollowUpJob finalDeadlineJob;
	@Autowired private MatchCancellationService cancellation;
	@Autowired private MatchApplicationService participation;
	@Autowired private PushSubscriptionRepository subscriptions;
	@Autowired private UserRepository users;
	@Autowired private CourtRepository courts;
	@Autowired private CourtSlotRepository courtSlots;
	@Autowired private MatchRepository matches;
	@Autowired private MatchApplicationRepository applications;
	@Autowired private MatchProposalRepository matchProposals;
	@Autowired private MatchProposalService proposals;
	@Autowired private MatchResultService results;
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

	@DynamicPropertySource
	static void keys(DynamicPropertyRegistry registry) {
		registry.add("rallit.web-push.public-key", KEYS::publicKey);
		registry.add("rallit.web-push.private-key", KEYS::privateKey);
	}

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
			jdbc.update("delete from match_game_player where match_game_id in (select id from match_game where match_id = ?)", id);
			jdbc.update("delete from match_game where match_id = ?", id);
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
	void savesOneReminderPerMemberWhenTwoServersRunTogether(CapturedOutput output) throws Exception {
		race(() -> run(job::run), () -> run(job::run));

		assertThat(output).doesNotContain("Scheduled notification");

		assertThat(types(matchId)).containsExactly("MATCH_REMINDER", "MATCH_REMINDER");
		assertThat(jdbc.queryForList("select recipient_user_id from notification where match_id = ?", Long.class, matchId))
				.containsExactlyInAnyOrder(host.getId(), member.getId());
	}

	@RepeatedTest(ROUNDS)
	void neverRemindsAfterTheHostCanceled(CapturedOutput output) throws Exception {
		race(() -> run(job::run), this::cancel);

		assertThat(output).doesNotContain("Scheduled notification");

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

	@RepeatedTest(ROUNDS)
	void neverRemindsAfterTheParticipantLeft(CapturedOutput output) throws Exception {
		race(() -> run(job::run), this::leave);

		assertThat(output).doesNotContain("Scheduled notification");
		assertThat(types(matchId)).isIn(List.of("PARTICIPATION_CANCELED"),
				List.of("MATCH_REMINDER", "MATCH_REMINDER", "PARTICIPATION_CANCELED"));
	}

	@Test
	void checksTheParticipantsAgainAfterWaitingForOneToLeave() throws Exception {
		try (var executor = Executors.newSingleThreadExecutor()) {
			transaction.execute(status -> {
				leave();
				entityManager.flush();
				var waiting = executor.submit(job::run);
				assertThatThrownBy(() -> waiting.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				return waiting;
			}).get(10, TimeUnit.SECONDS);
		}

		assertThat(types(matchId)).containsExactly("PARTICIPATION_CANCELED");
	}

	@Test
	void movesOnFromAMatchThatStaysLocked(CapturedOutput output) throws Exception {
		long other = openWithParticipant("2");
		try (var executor = Executors.newSingleThreadExecutor()) {
			transaction.executeWithoutResult(status -> {
				matches.findByIdForUpdate(matchId);
				assertThat(executor.submit(job::run)).succeedsWithin(Duration.ofSeconds(10));
			});
		}

		assertThat(output).contains("Scheduled notification failed: type=MATCH_REMINDER, matchId=" + matchId);
		assertThat(types(matchId)).isEmpty();
		assertThat(types(other)).hasSize(2);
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

	@ParameterizedTest
	@CsvSource({
			"2026-12-22T18:00, 2026-12-23T14:00, 내일 14시, 21600",
			"2026-12-22T22:30, 2026-12-23T00:00, 내일 0시, 5400",
			"2026-12-23T08:00, 2026-12-23T14:00, 오늘 14시, 21600",
			"2026-12-23T11:00, 2026-12-23T14:00, 오늘 14시, 10800"})
	void keepsTheReminderPushUntilMidnightOrTheStart(LocalDateTime now, LocalDateTime startsAt, String title,
			String timeToLive) throws Exception {
		jdbc.update("update match_application set status = 'CANCELED', closed_at = now() where match_id = ?", matchId);
		long upcoming = openWithParticipant("2", seoul(startsAt));
		when(clock.instant()).thenReturn(seoul(now));
		try (var push = new FakePushService()) {
			subscriptions.save(push.subscription(member, "/phone"));

			job.run();

			var request = push.take();
			assertThat(request.header("Ttl")).isEqualTo(timeToLive);
			assertThat(JsonPath.<String>read(request.payload(), "$.type")).isEqualTo("MATCH_REMINDER");
			assertThat(JsonPath.<String>read(request.payload(), "$.title")).isEqualTo(title);
			assertThat(JsonPath.<Number>read(request.payload(), "$.matchId").longValue()).isEqualTo(upcoming);
			assertThat(JsonPath.<Number>read(request.payload(), "$.applicationId").longValue()).isPositive();
		}
	}

	@Test
	void keepsTheUnderCapacityPushUntilTheRecruitmentDeadline() throws Exception {
		jdbc.update("update match_application set status = 'CANCELED', closed_at = now() where match_id = ?", matchId);
		when(clock.instant()).thenReturn(STARTS_AT.minus(Duration.ofHours(4)));
		try (var push = new FakePushService()) {
			subscriptions.save(push.subscription(host, "/phone"));

			job.run();

			var request = push.take();
			assertThat(request.header("Ttl")).isEqualTo("7200");
			assertThat(JsonPath.<String>read(request.payload(), "$.type")).isEqualTo("MATCH_UNDER_CAPACITY");
			assertThat(JsonPath.<Object>read(request.payload(), "$.applicationId")).isNull();
			assertThat(JsonPath.<Object>read(request.payload(), "$.proposalId")).isNull();
		}
	}

	@Test
	void keepsTheResultReminderPushUntilTheResultIsConfirmed() throws Exception {
		when(clock.instant()).thenReturn(RESULT_CONFIRM_AT.minus(Duration.ofHours(1)));
		try (var push = new FakePushService()) {
			subscriptions.save(push.subscription(member, "/phone"));

			job.run();

			var request = push.take();
			assertThat(request.header("Ttl")).isEqualTo("3600");
			assertThat(JsonPath.<String>read(request.payload(), "$.type")).isEqualTo("MATCH_RESULT_REMINDER");
			assertThat(JsonPath.<Number>read(request.payload(), "$.matchId").longValue()).isEqualTo(matchId);
			assertThat(JsonPath.<Object>read(request.payload(), "$.applicationId")).isNull();
		}
	}

	@Test
	void checksTheGamesAgainAfterWaitingForOneToBeRecorded() throws Exception {
		when(clock.instant()).thenReturn(RESULT_CONFIRM_AT.minus(Duration.ofHours(24)));
		try (var executor = Executors.newSingleThreadExecutor()) {
			transaction.execute(status -> {
				results.addGame(host.getId(), matchId, new MatchGameRequest(Set.of(host.getId()),
						Set.of(member.getId()), Set.of(), null, null));
				entityManager.flush();
				var waiting = executor.submit(job::run);
				assertThatThrownBy(() -> waiting.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				return waiting;
			}).get(10, TimeUnit.SECONDS);
		}

		assertThat(types(matchId)).isEmpty();
	}

	@Test
	void neverRemindsWhenTheResultIsConfirmedWhileWaiting() throws Exception {
		when(clock.instant()).thenReturn(RESULT_CONFIRM_AT.minusSeconds(1));
		try (var executor = Executors.newSingleThreadExecutor()) {
			transaction.execute(status -> {
				matches.findByIdForUpdate(matchId);
				var waiting = executor.submit(job::run);
				assertThatThrownBy(() -> waiting.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				when(clock.instant()).thenReturn(RESULT_CONFIRM_AT);
				return waiting;
			}).get(10, TimeUnit.SECONDS);
		}

		assertThat(types(matchId)).isEmpty();
	}

	@Test
	void keepsTheOverdueProposalPushUntilTheStart() throws Exception {
		var dueAt = STARTS_AT.minus(Duration.ofHours(2));
		long proposalId = matchProposals.save(MatchProposal.create(matches.getReferenceById(matchId),
				member(Gender.MALE), null, dueAt)).getId();
		jdbc.update("update match set status = 'CONFIRMED' where id = ?", matchId);
		jdbc.update("update match_application set status = 'CANCELED', closed_at = now() where match_id = ?", matchId);
		when(clock.instant()).thenReturn(dueAt);
		try (var push = new FakePushService()) {
			subscriptions.save(push.subscription(host, "/phone"));

			job.run();

			var request = push.take();
			assertThat(request.header("Ttl")).isEqualTo("7200");
			assertThat(JsonPath.<String>read(request.payload(), "$.type")).isEqualTo("PROPOSAL_EXPIRED");
			assertThat(JsonPath.<Number>read(request.payload(), "$.proposalId").longValue()).isEqualTo(proposalId);
		}
	}

	@Test
	void keepsTheFinalDeadlineConfirmationPushUntilTheStart() throws Exception {
		when(clock.instant()).thenReturn(STARTS_AT.minus(Duration.ofHours(2)));
		try (var push = new FakePushService()) {
			subscriptions.save(push.subscription(host, "/host"));
			subscriptions.save(push.subscription(member, "/phone"));

			finalDeadlineJob.run();

			var requests = List.of(push.take(), push.take());
			assertThat(requests).extracting(FakePushService.Request::path).containsExactlyInAnyOrder("/host", "/phone");
			assertThat(requests).allSatisfy(request -> {
				assertThat(request.header("Ttl")).isEqualTo("7200");
				assertThat(JsonPath.<String>read(request.payload(), "$.type")).isEqualTo("MATCH_CONFIRMED");
			});
		}
	}

	@Test
	void keepsTheFinalDeadlineCancellationPushUntilTheStart() throws Exception {
		jdbc.update("update match_application set status = 'CANCELED', closed_at = now() where match_id = ?", matchId);
		when(clock.instant()).thenReturn(STARTS_AT.minus(Duration.ofMinutes(30)));
		try (var push = new FakePushService()) {
			subscriptions.save(push.subscription(host, "/host"));

			finalDeadlineJob.run();

			var request = push.take();
			assertThat(request.header("Ttl")).isEqualTo("1800");
			assertThat(JsonPath.<String>read(request.payload(), "$.type")).isEqualTo("MATCH_CANCELED");
			assertThat(JsonPath.<Object>read(request.payload(), "$.applicationId")).isNull();
		}
	}

	@Test
	void neverPushesTheFinalDeadlineFollowUpAfterTheStart() throws Exception {
		when(clock.instant()).thenReturn(STARTS_AT.plus(Duration.ofMinutes(30)));
		try (var push = new FakePushService()) {
			subscriptions.save(push.subscription(host, "/host"));
			subscriptions.save(push.subscription(member, "/phone"));

			finalDeadlineJob.run();

			assertThat(types(matchId)).containsExactly("MATCH_CONFIRMED", "MATCH_CONFIRMED");
			assertThat(push.takeWithin(500)).isNull();
		}
	}

	private static Instant seoul(LocalDateTime time) {
		return time.atZone(TimeConfig.SERVICE_ZONE).toInstant();
	}

	private Object cancel() {
		return cancellation.cancelByHost(host.getId(), matchId, new MatchCancelRequest(MatchCancelReason.WEATHER, null));
	}

	private Object leave() {
		return participation.cancel(member.getId(), jdbc.queryForObject(
				"select id from match_application where match_id = ?", Long.class, matchId),
				MatchApplicationCancelReason.SCHEDULE_CONFLICT);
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
		return openWithParticipant(courtNumber, STARTS_AT);
	}

	private long openWithParticipant(String courtNumber, Instant startsAt) {
		var slot = courtSlots.save(EntityFixtures.courtSlot(court, host, courtNumber, startsAt));
		var match = matches.save(Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.DOUBLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(startsAt.minus(Duration.ofHours(2))).build());
		matchIds.add(match.getId());
		var application = MatchApplication.create(match, member, OPENED_AT,
				slot.getStartsAt().minus(Duration.ofHours(2)));
		EntityFixtures.confirm(application, OPENED_AT);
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
