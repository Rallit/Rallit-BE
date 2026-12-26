package com.rallit.domain.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchCancelReason;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.notification.service.MatchReminder;
import com.rallit.domain.notification.service.ScheduledNotificationJob;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.global.config.TimeConfig;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@Transactional
class ScheduledNotificationIntegrationTest extends IntegrationTestSupport {

	private static final Instant OPENED_AT = seoul("2026-12-20T12:00");
	private static final Instant STARTS_AT = seoul("2026-12-23T14:00");
	private static final String PLACE = "장충 테니스장";

	@Autowired private ScheduledNotificationJob job;
	@Autowired private MatchReminder reminder;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@MockitoBean private Clock clock;

	private final AtomicReference<Instant> now = new AtomicReference<>(OPENED_AT);
	private Court court;
	private User host;
	private User member;

	@BeforeEach
	void setUp() {
		when(clock.instant()).thenAnswer(call -> now.get());
		court = Court.builder().name(PLACE).address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		host = member(Gender.MALE);
		member = member(Gender.FEMALE);
	}

	@Test
	void remindsTheHostAndParticipantsAtSixTheEveningBefore() {
		var match = open(STARTS_AT);
		var application = accept(match, member, OPENED_AT);

		runAt("2026-12-22T17:59:59.999999");
		assertThat(notifications(match)).isEmpty();

		runAt("2026-12-22T18:00");
		runAt("2026-12-22T18:01");

		assertThat(notifications(match)).containsExactlyInAnyOrder(
				new Row(host, "MATCH_REMINDER", "내일 14시", PLACE, null, null),
				new Row(member, "MATCH_REMINDER", "내일 14시", PLACE, application.getId(), null));
	}

	@Test
	void remindsAgainTwoHoursBeforeTheStart() {
		var match = open(STARTS_AT);
		var application = accept(match, member, OPENED_AT);
		runAt("2026-12-22T18:00");

		runAt("2026-12-23T11:59:59.999999");
		assertThat(notifications(match)).hasSize(2);

		runAt("2026-12-23T12:00");
		runAt("2026-12-23T13:59");

		assertThat(notifications(match)).hasSize(4).contains(
				new Row(host, "MATCH_REMINDER", "오늘 14시", PLACE, null, null),
				new Row(member, "MATCH_REMINDER", "오늘 14시", PLACE, application.getId(), null));
	}

	@Test
	void remindsTwiceOnTheEveningBeforeAMidnightMatch() {
		var match = open(seoul("2026-12-23T00:00"));
		accept(match, member, OPENED_AT);

		runAt("2026-12-22T18:00");
		assertThat(titles(match, member)).containsExactly("내일 0시");

		runAt("2026-12-22T22:00");
		assertThat(titles(match, member)).containsExactly("내일 0시", "내일 0시");
		assertThat(titles(match, host)).containsExactly("내일 0시", "내일 0시");
	}

	@Test
	void sendsAMissedReminderLateWithTheDayItIsSent() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);

		runAt("2026-12-23T00:00");
		assertThat(titles(match, member)).containsExactly("오늘 14시");

		runAt("2026-12-23T12:00");
		assertThat(titles(match, member)).containsExactly("오늘 14시", "오늘 14시");
	}

	@Test
	void sendsOnlyOneReminderWhenBothWereMissed() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);

		runAt("2026-12-23T12:30");
		runAt("2026-12-23T12:31");

		assertThat(titles(match, member)).containsExactly("오늘 14시");
		assertThat(titles(match, host)).containsExactly("오늘 14시");
	}

	@Test
	void sendsNothingOnceTheMatchHasStarted() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);

		runAt("2026-12-23T14:00");

		assertThat(notifications(match)).isEmpty();
	}

	@Test
	void remindsForAMatchTheHostConfirmed() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);
		match.confirmWithCurrentPlayers(0, 1, seoul("2026-12-22T15:00"));

		runAt("2026-12-22T18:00");

		assertThat(titles(match, member)).containsExactly("내일 14시");
		assertThat(titles(match, host)).containsExactly("내일 14시");
	}

	@Test
	void sendsNoReminderForACanceledMatch() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);
		match.cancel(MatchCancelReason.WEATHER, null, OPENED_AT);

		runAt("2026-12-22T18:00");

		assertThat(notifications(match)).isEmpty();
	}

	@Test
	void sendsNoReminderWithoutConfirmedParticipants() {
		var match = open(STARTS_AT);
		apply(match, member);
		accept(match, member(Gender.MALE), OPENED_AT).cancel(MatchApplicationCancelReason.SCHEDULE_CONFLICT, OPENED_AT);

		runAt("2026-12-22T18:00");
		assertThat(reminder.findDueMatchIdsByDedupeKey()).isEmpty();
		runAt("2026-12-23T12:00");

		assertThat(titles(match, host)).doesNotContain("내일 14시", "오늘 14시");
	}

	@Test
	void skipsTheReminderThatPassedBeforeTheMemberWasAccepted() {
		var match = open(STARTS_AT);
		accept(match, member, seoul("2026-12-22T18:00"));
		var late = member(Gender.MALE);
		accept(match, late, seoul("2026-12-22T18:00:00.000001"));

		runAt("2026-12-22T18:01");

		assertThat(titles(match, member)).containsExactly("내일 14시");
		assertThat(titles(match, late)).isEmpty();
		assertThat(reminder.findDueMatchIdsByDedupeKey()).doesNotContainKey(
				"MATCH_REMINDER:DAY_BEFORE:%d:%d:2026-12-23T05:00:00Z".formatted(match.getId(), late.getId()));

		runAt("2026-12-23T12:00");
		assertThat(titles(match, late)).containsExactly("오늘 14시");
	}

	@Test
	void doesNotRemindTheHostWhenEveryoneWasAcceptedAfterTheReminder() {
		var match = open(STARTS_AT);
		accept(match, member, seoul("2026-12-22T19:00"));

		runAt("2026-12-22T19:01");
		assertThat(notifications(match)).isEmpty();

		runAt("2026-12-23T12:00");
		assertThat(titles(match, host)).containsExactly("오늘 14시");
	}

	@Test
	void remindsAgainWhenTheMatchMovesToAnotherTime() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);
		runAt("2026-12-22T18:00");

		move(match, seoul("2026-12-23T16:00"));
		runAt("2026-12-22T18:01");
		runAt("2026-12-22T18:02");

		assertThat(titles(match, member)).containsExactly("내일 14시", "내일 16시");
	}

	private record Row(Long recipientId, String type, String title, String body, Long applicationId, Long proposalId) {

		private Row(User recipient, String type, String title, String body, Long applicationId, Long proposalId) {
			this(recipient.getId(), type, title, body, applicationId, proposalId);
		}
	}

	private List<Row> notifications(Match match) {
		return jdbc.query("select * from notification where match_id = ? order by id",
				(row, index) -> new Row(row.getLong("recipient_user_id"), row.getString("type"), row.getString("title"),
						row.getString("body"), row.getObject("match_application_id", Long.class),
						row.getObject("match_proposal_id", Long.class)), match.getId());
	}

	private List<String> titles(Match match, User recipient) {
		return notifications(match).stream().filter(row -> row.recipientId().equals(recipient.getId()))
				.map(Row::title).toList();
	}

	private void runAt(String time) {
		now.set(seoul(time));
		entityManager.flush();
		entityManager.clear();
		job.run();
	}

	private MatchApplication accept(Match match, User applicant, Instant acceptedAt) {
		var application = apply(match, applicant);
		application.accept(acceptedAt);
		return application;
	}

	private MatchApplication apply(Match match, User applicant) {
		var application = MatchApplication.create(match, applicant, OPENED_AT);
		entityManager.persist(application);
		return application;
	}

	private void move(Match match, Instant startsAt) {
		jdbc.update("""
				update court_slot set starts_at = ?::timestamptz, ends_at = ?::timestamptz + interval '2 hours'
				where id = (select court_slot_id from match where id = ?)
				""", startsAt.toString(), startsAt.toString(), match.getId());
	}

	private Match open(Instant startsAt) {
		var slot = EntityFixtures.courtSlot(court, host, UUID.randomUUID().toString().substring(0, 8), startsAt);
		entityManager.persist(slot);
		var match = Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.DOUBLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(startsAt.minus(Duration.ofHours(1))).build();
		entityManager.persist(match);
		return match;
	}

	private User member(Gender gender) {
		var user = EntityFixtures.user(entityManager, "예약" + UUID.randomUUID().toString().substring(0, 8), gender);
		entityManager.persist(user);
		return user;
	}

	private static Instant seoul(String time) {
		return LocalDateTime.parse(time).atZone(TimeConfig.SERVICE_ZONE).toInstant();
	}
}
