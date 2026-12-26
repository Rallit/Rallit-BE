package com.rallit.domain.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.court.repository.CourtSlotRepository;
import com.rallit.domain.match.dto.request.MatchProposalCreateRequest;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.service.MatchApplicationService;
import com.rallit.domain.match.service.MatchProposalService;
import com.rallit.domain.notification.dto.PushSubscriptionRequest;
import com.rallit.domain.notification.entity.PushSubscription;
import com.rallit.domain.notification.repository.PushSubscriptionRepository;
import com.rallit.domain.notification.service.PushSubscriptionService;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
class PushNotificationIntegrationTest extends IntegrationTestSupport {

	private static final FakePushService.VapidKeyPair KEYS = FakePushService.vapidKeys();

	@Autowired private MatchApplicationService applications;
	@Autowired private MatchProposalService proposals;
	@Autowired private PushSubscriptionService registration;
	@Autowired private PushSubscriptionRepository subscriptions;
	@Autowired private UserRepository users;
	@Autowired private CourtRepository courts;
	@Autowired private CourtSlotRepository courtSlots;
	@Autowired private MatchRepository matches;
	@Autowired private EntityManager entityManager;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private TransactionTemplate transaction;

	private final FakePushService push = new FakePushService();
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
		court = courts.save(EntityFixtures.court());
		host = member(Gender.MALE);
		member = member(Gender.FEMALE);
		var startsAt = Instant.now().truncatedTo(ChronoUnit.HOURS).plus(3, ChronoUnit.DAYS);
		var slot = courtSlots.save(EntityFixtures.courtSlot(court, host, "3", startsAt));
		matchId = matches.save(Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.DOUBLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(startsAt.minus(1, ChronoUnit.HOURS)).build()).getId();
	}

	@AfterEach
	void tearDown() {
		push.close();
		for (String table : List.of("notification", "match_proposal", "match_application")) {
			jdbc.update("delete from " + table + " where match_id = ?", matchId);
		}
		jdbc.update("delete from match where id = ?", matchId);
		jdbc.update("delete from court_slot where court_id = ?", court.getId());
		jdbc.update("delete from court where id = ?", court.getId());
		for (User user : List.of(host, member)) {
			jdbc.update("delete from users where id = ?", user.getId());
		}
	}

	@Test
	void pushesTheSavedNotificationToEveryBrowserOfTheRecipient() throws Exception {
		subscribe(host, "/phone");
		subscribe(host, "/laptop");
		subscribe(member, "/applicant");

		long applicationId = applications.apply(member.getId(), matchId).applicationId();

		var received = List.of(push.take(), push.take());
		assertThat(received).extracting(FakePushService.Request::path).containsExactlyInAnyOrder("/phone", "/laptop");
		var saved = jdbc.queryForMap("select id, title, body from notification where match_id = ?", matchId);
		assertThat(received).allSatisfy(request -> {
			assertThat(JsonPath.<Number>read(request.payload(), "$.notificationId").longValue()).isEqualTo(saved.get("id"));
			assertThat(JsonPath.<String>read(request.payload(), "$.type")).isEqualTo("APPLICATION_RECEIVED");
			assertThat(JsonPath.<String>read(request.payload(), "$.title")).isEqualTo(saved.get("title"));
			assertThat(JsonPath.<String>read(request.payload(), "$.body")).isEqualTo(saved.get("body"));
			assertThat(JsonPath.<Number>read(request.payload(), "$.matchId").longValue()).isEqualTo(matchId);
			assertThat(JsonPath.<Number>read(request.payload(), "$.applicationId").longValue()).isEqualTo(applicationId);
			assertThat(JsonPath.<Object>read(request.payload(), "$.proposalId")).isNull();
		});
		assertThat(push.takeWithin(500)).isNull();
	}

	@Test
	void pushesNothingWhenTheRequestIsRolledBack() throws Exception {
		subscribe(host, "/phone");

		transaction.executeWithoutResult(status -> {
			applications.apply(member.getId(), matchId);
			status.setRollbackOnly();
		});

		assertThat(push.takeWithin(1000)).isNull();
	}

	@Test
	void doesNotMakeTheApplicantWaitForThePushService() throws Exception {
		subscribe(host, "/phone");
		push.replySlowly("/phone", 3000);
		var startedAt = Instant.now();

		applications.apply(member.getId(), matchId);

		assertThat(Duration.between(startedAt, Instant.now())).isLessThan(Duration.ofSeconds(2));
		assertThat(push.take()).isNotNull();
	}

	@Test
	void forgetsABrowserThatNoLongerReceivesAndStillReachesTheRest() throws Exception {
		subscribe(host, "/gone");
		subscribe(host, "/refused");
		subscribe(host, "/phone");
		push.reply("/gone", 410);
		push.reply("/refused", 400);

		applications.apply(member.getId(), matchId);

		assertThat(List.of(push.take(), push.take(), push.take())).extracting(FakePushService.Request::path)
				.containsExactlyInAnyOrder("/gone", "/refused", "/phone");
		await().untilAsserted(() -> assertThat(
				jdbc.queryForList("select endpoint from push_subscription where user_id = ? order by id", String.class,
						host.getId())).containsExactly(push.origin() + "/refused", push.origin() + "/phone"));
	}

	@Test
	void doesNotLetASlowBrowserDelayTheOthers() throws Exception {
		subscribe(host, "/slow");
		subscribe(host, "/phone");
		push.replySlowly("/slow", 3000);

		applications.apply(member.getId(), matchId);

		assertThat(List.of(push.take(), push.takeWithin(2000))).extracting(FakePushService.Request::path)
				.containsExactlyInAnyOrder("/slow", "/phone");
	}

	@Test
	void stopsRetryingWhenAnotherMemberTakesOverTheBrowser() throws Exception {
		subscribe(host, "/shared");
		push.reply("/shared", 503, 201);
		applications.apply(member.getId(), matchId);
		assertThat(push.take()).isNotNull();

		jdbc.update("update push_subscription set user_id = ? where user_id = ?", member.getId(), host.getId());

		assertThat(push.takeWithin(2500)).isNull();
	}

	@Test
	void pushesOnlyTheLatestRejectionWhenTheMemberChangesTheirMind() throws Exception {
		subscribe(host, "/phone");
		long proposalId = proposals.propose(host.getId(),
				new MatchProposalCreateRequest(member.getId(), matchId, null, null)).proposalId();

		transaction.executeWithoutResult(status -> {
			proposals.reject(member.getId(), proposalId);
			proposals.cancelRejection(member.getId(), proposalId);
			proposals.reject(member.getId(), proposalId);
		});

		assertThat(JsonPath.<String>read(push.take().payload(), "$.type")).isEqualTo("PROPOSAL_REJECTED");
		assertThat(push.takeWithin(1000)).isNull();
	}

	@Test
	void keepsTheBrowserLimitWhenTwoBrowsersRegisterTogether() throws Exception {
		for (int device = 1; device < PushSubscription.MAX_PER_USER; device++) {
			subscribe(host, "/device" + device);
		}

		try (var executor = Executors.newSingleThreadExecutor()) {
			transaction.execute(status -> {
				registration.register(host.getId(), request("/phone"));
				var other = executor.submit(() -> registration.register(host.getId(), request("/laptop")));
				assertThatThrownBy(() -> other.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
				return other;
			}).get(10, TimeUnit.SECONDS);
		}

		assertThat(jdbc.queryForList("select endpoint from push_subscription where user_id = ?", String.class,
				host.getId())).hasSize(PushSubscription.MAX_PER_USER)
				.contains(push.origin() + "/phone", push.origin() + "/laptop");
	}

	private PushSubscriptionRequest request(String path) {
		return new PushSubscriptionRequest(push.origin() + path,
				new PushSubscriptionRequest.Keys(push.p256dh(), push.auth()));
	}

	private void subscribe(User user, String path) {
		subscriptions.save(push.subscription(user, path));
	}

	private User member(Gender gender) {
		return users.save(EntityFixtures.user(entityManager, "푸시" + UUID.randomUUID().toString().substring(0, 8), gender));
	}
}
