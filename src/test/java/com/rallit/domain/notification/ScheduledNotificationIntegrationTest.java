package com.rallit.domain.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.dto.response.MyMatchApplicationListItemResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchGame;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchCancelReason;
import com.rallit.domain.match.enums.MatchGameOutcome;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.service.MatchApplicationExpiryJob;
import com.rallit.domain.match.service.MatchApplicationService;
import com.rallit.domain.notification.repository.NotificationRepository;
import com.rallit.domain.notification.service.MatchReminder;
import com.rallit.domain.notification.service.MatchResultReminder;
import com.rallit.domain.notification.service.PaymentDueReminder;
import com.rallit.domain.notification.service.ProposalExpiry;
import com.rallit.domain.notification.service.ScheduledNotificationJob;
import com.rallit.domain.notification.service.UnderCapacityAlert;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.global.config.TimeConfig;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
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
class ScheduledNotificationIntegrationTest extends IntegrationTestSupport {

	private static final Instant OPENED_AT = seoul("2026-12-20T12:00");
	private static final Instant STARTS_AT = seoul("2026-12-23T14:00");
	private static final String PLACE = "장충 테니스장";
	private static final String TIME_AND_PLACE = "12.23(수) 14시 · 장충 테니스장";

	@Autowired private ScheduledNotificationJob job;
	@Autowired private MatchApplicationExpiryJob expiryJob;
	@Autowired private MatchApplicationService participation;
	@Autowired private MatchReminder reminder;
	@Autowired private ProposalExpiry proposalExpiry;
	@Autowired private UnderCapacityAlert underCapacity;
	@Autowired private PaymentDueReminder paymentDueReminder;
	@Autowired private MatchResultReminder resultReminder;
	@Autowired private NotificationRepository notifications;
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
		assertThat(sent(match, "MATCH_REMINDER")).isEmpty();

		runAt("2026-12-22T18:00");
		runAt("2026-12-22T18:01");

		assertThat(sent(match, "MATCH_REMINDER")).containsExactlyInAnyOrder(
				new Row(host, "MATCH_REMINDER", "내일 14시", PLACE, null, null),
				new Row(member, "MATCH_REMINDER", "내일 14시", PLACE, application.getId(), null));
	}

	@Test
	void remindsAgainThreeHoursBeforeTheStart() {
		var match = open(STARTS_AT);
		var application = accept(match, member, OPENED_AT);
		runAt("2026-12-22T18:00");

		runAt("2026-12-23T10:59:59.999999");
		assertThat(sent(match, "MATCH_REMINDER")).hasSize(2);

		runAt("2026-12-23T11:00");
		runAt("2026-12-23T13:59");

		assertThat(sent(match, "MATCH_REMINDER")).hasSize(4).contains(
				new Row(host, "MATCH_REMINDER", "오늘 14시", PLACE, null, null),
				new Row(member, "MATCH_REMINDER", "오늘 14시", PLACE, application.getId(), null));
	}

	@Test
	void remindsTwiceOnTheEveningBeforeAMidnightMatch() {
		var match = open(seoul("2026-12-23T00:00"));
		accept(match, member, OPENED_AT);

		runAt("2026-12-22T18:00");
		assertThat(reminders(match, member)).containsExactly("내일 0시");

		runAt("2026-12-22T21:00");
		assertThat(reminders(match, member)).containsExactly("내일 0시", "내일 0시");
		assertThat(reminders(match, host)).containsExactly("내일 0시", "내일 0시");
	}

	@Test
	void sendsAMissedReminderLateWithTheDayItIsSent() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);

		runAt("2026-12-23T00:00");
		assertThat(reminders(match, member)).containsExactly("오늘 14시");

		runAt("2026-12-23T11:00");
		assertThat(reminders(match, member)).containsExactly("오늘 14시", "오늘 14시");
	}

	@Test
	void sendsOnlyOneReminderWhenBothWereMissed() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);

		runAt("2026-12-23T11:30");
		runAt("2026-12-23T11:31");

		assertThat(reminders(match, member)).containsExactly("오늘 14시");
		assertThat(reminders(match, host)).containsExactly("오늘 14시");
	}

	@Test
	void sendsNothingOnceTheMatchHasStarted() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);

		runAt("2026-12-23T14:00");

		assertThat(sent(match, "MATCH_REMINDER")).isEmpty();
	}

	@Test
	void remindsForAMatchTheHostConfirmed() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);
		match.confirmWithCurrentPlayers(0, 1, seoul("2026-12-22T15:00"));

		runAt("2026-12-22T18:00");

		assertThat(reminders(match, member)).containsExactly("내일 14시");
		assertThat(reminders(match, host)).containsExactly("내일 14시");
	}

	@Test
	void sendsNoReminderForACanceledMatch() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);
		match.cancel(MatchCancelReason.WEATHER, null, OPENED_AT);

		runAt("2026-12-22T18:00");

		assertThat(sent(match, "MATCH_REMINDER")).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"COMPLETED", "CANCELED"})
	void checksTheMatchAgainBeforeReminding(String status) {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);
		at("2026-12-22T18:00");
		jdbc.update("update match set status = ? where id = ?", status, match.getId());

		reminder.send(match.getId());

		assertThat(sent(match, "MATCH_REMINDER")).isEmpty();
	}

	@Test
	void sendsNoReminderWithoutConfirmedParticipants() {
		var match = open(STARTS_AT);
		apply(match, member);
		accept(match, member(Gender.MALE), OPENED_AT).cancel(MatchApplicationCancelReason.SCHEDULE_CONFLICT, OPENED_AT);

		runAt("2026-12-22T18:00");
		assertThat(reminder.findDueMatchIdsByDedupeKey()).isEmpty();
		runAt("2026-12-23T11:00");

		assertThat(sent(match, "MATCH_REMINDER")).isEmpty();
	}

	@Test
	void skipsTheReminderThatPassedBeforeTheMemberWasAccepted() {
		var match = open(STARTS_AT);
		accept(match, member, seoul("2026-12-22T18:00"));
		var late = member(Gender.MALE);
		accept(match, late, seoul("2026-12-22T18:00:00.000001"));

		runAt("2026-12-22T18:01");

		assertThat(reminders(match, member)).containsExactly("내일 14시");
		assertThat(reminders(match, late)).isEmpty();
		assertThat(reminder.findDueMatchIdsByDedupeKey()).doesNotContainKey(
				"MATCH_REMINDER:DAY_BEFORE:%d:%d:2026-12-23T05:00:00Z".formatted(match.getId(), late.getId()));

		runAt("2026-12-23T11:00");
		assertThat(reminders(match, late)).containsExactly("오늘 14시");
	}

	@Test
	void doesNotRemindTheHostWhenEveryoneWasAcceptedAfterTheReminder() {
		var match = open(STARTS_AT);
		accept(match, member, seoul("2026-12-22T19:00"));

		runAt("2026-12-22T19:01");
		assertThat(sent(match, "MATCH_REMINDER")).isEmpty();

		runAt("2026-12-23T11:00");
		assertThat(reminders(match, host)).containsExactly("오늘 14시");
	}

	@Test
	void remindsAgainWhenTheMatchMovesToAnotherTime() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);
		runAt("2026-12-22T18:00");

		move(match, seoul("2026-12-23T16:00"));
		runAt("2026-12-22T18:01");
		runAt("2026-12-22T18:02");

		assertThat(reminders(match, member)).containsExactly("내일 14시", "내일 16시");
	}

	@Test
	void tellsTheHostOnceWhenTheReplyDeadlinePasses() {
		var match = open(STARTS_AT);
		var proposal = propose(match, member, seoul("2026-12-21T12:00"));

		runAt("2026-12-21T11:59:59.999999");
		assertThat(sent(match, "PROPOSAL_EXPIRED")).isEmpty();

		runAt("2026-12-21T12:00");
		runAt("2026-12-21T12:01");

		assertThat(sent(match, "PROPOSAL_EXPIRED")).containsExactly(new Row(host, "PROPOSAL_EXPIRED",
				"보낸 제안의 답장 기한이 지났어요", TIME_AND_PLACE, null, proposal.getId()));
		assertThat(proposalStatus(proposal)).isEqualTo("PENDING");
	}

	@Test
	void leavesProposalsThatCanStillBeAnswered() {
		var match = open(STARTS_AT);
		var overdue = propose(match, member, seoul("2026-12-21T12:00"));
		propose(match, member(Gender.MALE), seoul("2026-12-21T12:00:00.000001"));

		runAt("2026-12-21T12:00");

		assertThat(sent(match, "PROPOSAL_EXPIRED")).extracting(Row::proposalId).containsExactly(overdue.getId());
	}

	@Test
	void checksTheStartAgainBeforeReportingAProposal() {
		var match = open(STARTS_AT);
		propose(match, member, seoul("2026-12-21T12:00"));
		at("2026-12-23T14:00");

		assertThat(proposalExpiry.findDueMatchIdsByDedupeKey()).isEmpty();
		proposalExpiry.send(match.getId());

		assertThat(sent(match, "PROPOSAL_EXPIRED")).isEmpty();
	}

	@Test
	void tellsTheHostLateButOnlyBeforeTheMatchStarts() {
		var match = open(STARTS_AT);
		propose(match, member, seoul("2026-12-21T12:00"));

		runAt("2026-12-23T14:00");
		assertThat(sent(match, "PROPOSAL_EXPIRED")).isEmpty();

		runAt("2026-12-23T13:59:59.999999");
		assertThat(sent(match, "PROPOSAL_EXPIRED")).hasSize(1);
	}

	@ParameterizedTest
	@ValueSource(strings = {"REJECTED", "ACCEPTED", "EXPIRED"})
	void sendsNothingForAProposalThatIsAlreadyClosed(String status) {
		var match = open(STARTS_AT);
		var proposal = propose(match, member, seoul("2026-12-21T12:00"));
		var waiting = propose(match, member(Gender.MALE), seoul("2026-12-21T12:00"));
		entityManager.flush();
		jdbc.update("update match_proposal set status = ? where id = ?", status, proposal.getId());

		runAt("2026-12-21T12:00");

		assertThat(sent(match, "PROPOSAL_EXPIRED")).extracting(Row::proposalId).containsExactly(waiting.getId());
	}

	@Test
	void tellsTheHostAgainAboutAProposalSentAgain() {
		var match = open(STARTS_AT);
		var first = propose(match, member, seoul("2026-12-21T12:00"));
		runAt("2026-12-21T12:00");
		jdbc.update("update match_proposal set status = 'EXPIRED' where id = ?", first.getId());
		var second = propose(match, member, seoul("2026-12-22T12:00"));

		runAt("2026-12-22T11:59");
		assertThat(sent(match, "PROPOSAL_EXPIRED")).hasSize(1);
		runAt("2026-12-22T12:00");

		assertThat(sent(match, "PROPOSAL_EXPIRED")).extracting(Row::proposalId)
				.containsExactly(first.getId(), second.getId());
	}

	@Test
	void saysNothingAboutAProposalTheHostAlreadySentAgain() {
		var match = open(STARTS_AT);
		var first = propose(match, member, seoul("2026-12-21T12:00"));
		entityManager.flush();
		jdbc.update("update match_proposal set status = 'EXPIRED' where id = ?", first.getId());
		propose(match, member, seoul("2026-12-22T12:00"));

		runAt("2026-12-21T12:01");

		assertThat(sent(match, "PROPOSAL_EXPIRED")).isEmpty();
	}

	@Test
	void tellsTheHostOnceWhenSeatsAreStillOpenFourHoursBefore() {
		var match = open(STARTS_AT);

		runAt("2026-12-23T09:59:59.999999");
		assertThat(sent(match, "MATCH_UNDER_CAPACITY")).isEmpty();

		runAt("2026-12-23T10:00");
		runAt("2026-12-23T10:01");

		assertThat(sent(match, "MATCH_UNDER_CAPACITY")).containsExactly(new Row(host, "MATCH_UNDER_CAPACITY",
				"인원이 아직 모이지 않았어요", TIME_AND_PLACE, null, null));
		assertThat(sent(match, "MATCH_REMINDER")).isEmpty();
	}

	@Test
	void reportsOpenSeatsLateButOnlyBeforeTheMatchStarts() {
		var match = open(STARTS_AT);

		runAt("2026-12-23T14:00");
		assertThat(sent(match, "MATCH_UNDER_CAPACITY")).isEmpty();

		runAt("2026-12-23T13:59:59.999999");
		assertThat(sent(match, "MATCH_UNDER_CAPACITY")).hasSize(1);
	}

	@Test
	void reportsOpenSeatsOfAMatchWithExtendedRecruitment() {
		var match = open(STARTS_AT);
		match.extendRecruitment(0, 0, seoul("2026-12-22T15:00"));

		runAt("2026-12-23T10:00");

		assertThat(sent(match, "MATCH_UNDER_CAPACITY")).hasSize(1);
	}

	@ParameterizedTest
	@CsvSource({"MALE, true", "FEMALE, true", "'MALE,FEMALE', false"})
	void countsTheSeatsOfEachGender(String accepted, boolean underCapacity) {
		var match = open(STARTS_AT);
		for (String gender : accepted.split(",")) {
			accept(match, member(Gender.valueOf(gender)), OPENED_AT);
		}

		runAt("2026-12-23T10:00");

		assertThat(sent(match, "MATCH_UNDER_CAPACITY")).hasSize(underCapacity ? 1 : 0);
	}

	@Test
	void reportsASeatThatOpensUpLater() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);
		var leaving = accept(match, member(Gender.MALE), OPENED_AT);
		entityManager.flush();
		runAt("2026-12-23T10:00");
		assertThat(underCapacity.findDueMatchIdsByDedupeKey()).doesNotContainValue(match.getId());
		assertThat(sent(match, "MATCH_UNDER_CAPACITY")).isEmpty();

		jdbc.update("update match_application set status = 'CANCELED', closed_at = now() where id = ?", leaving.getId());
		runAt("2026-12-23T10:30");

		assertThat(sent(match, "MATCH_UNDER_CAPACITY")).hasSize(1);
	}

	@Test
	void reportsOpenSeatsOnlyWhileRecruiting() {
		var confirmed = open(STARTS_AT);
		accept(confirmed, member, OPENED_AT);
		confirmed.confirmWithCurrentPlayers(0, 1, seoul("2026-12-22T15:00"));
		var canceled = open(STARTS_AT);
		canceled.cancel(MatchCancelReason.WEATHER, null, OPENED_AT);

		runAt("2026-12-23T10:00");

		assertThat(sent(confirmed, "MATCH_UNDER_CAPACITY")).isEmpty();
		assertThat(sent(canceled, "MATCH_UNDER_CAPACITY")).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"CONFIRMED", "CANCELED"})
	void checksTheMatchAgainBeforeReportingOpenSeats(String status) {
		var match = open(STARTS_AT);
		at("2026-12-23T10:00");
		jdbc.update("update match set status = ? where id = ?", status, match.getId());

		underCapacity.send(match.getId());

		assertThat(sent(match, "MATCH_UNDER_CAPACITY")).isEmpty();
	}

	@Test
	void checksTheSeatsAgainBeforeReportingThem() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);
		accept(match, member(Gender.MALE), OPENED_AT);
		at("2026-12-23T10:00");

		underCapacity.send(match.getId());

		assertThat(sent(match, "MATCH_UNDER_CAPACITY")).isEmpty();
	}

	@Test
	void saysNothingAboutOpenSeatsOfAMatchOpenedWithinFourHours() {
		now.set(seoul("2026-12-23T10:00"));
		var opened = open(STARTS_AT);
		now.set(seoul("2026-12-23T10:00:00.000001"));
		var openedLate = open(STARTS_AT);

		runAt("2026-12-23T10:01");

		assertThat(sent(opened, "MATCH_UNDER_CAPACITY")).hasSize(1);
		assertThat(sent(openedLate, "MATCH_UNDER_CAPACITY")).isEmpty();
		assertThat(underCapacity.findDueMatchIdsByDedupeKey()).doesNotContainValue(openedLate.getId());
	}

	@Test
	void expiresAPendingApplicationWhenTheAcceptDuePasses() {
		var match = open(STARTS_AT);
		var application = apply(match, member);

		runAt("2026-12-23T11:59:59.999999");
		assertThat(applicationStatus(application)).isEqualTo("PENDING");

		runAt("2026-12-23T12:00");
		runAt("2026-12-23T12:01");

		assertThat(applicationStatus(application)).isEqualTo("EXPIRED");
		assertThat(closedAt(application)).isEqualTo(seoul("2026-12-23T12:00"));
		assertThat(sent(match, "APPLICATION_EXPIRED")).containsExactly(new Row(member, "APPLICATION_EXPIRED",
				"호스트가 기한 안에 신청을 수락하지 않았어요", TIME_AND_PLACE, application.getId(), null));
	}

	@Test
	void expiresAnUnpaidApplicationAtThePaymentDueAndAReportedOneWhenTheMatchStarts() {
		var match = open(STARTS_AT);
		var unpaid = awaitPayment(match, member, OPENED_AT, seoul("2026-12-21T12:00"));
		var payer = member(Gender.MALE);
		var reported = awaitPayment(match, payer, OPENED_AT, seoul("2026-12-21T12:00"));
		reported.submitPaymentInfo("홍길동", "01012345678", OPENED_AT);
		reported.reportPayment(OPENED_AT);

		runAt("2026-12-21T11:59:59.999999");
		assertThat(applicationStatus(unpaid)).isEqualTo("PAYMENT_PENDING");

		runAt("2026-12-21T12:00");
		assertThat(applicationStatus(unpaid)).isEqualTo("EXPIRED");
		assertThat(applicationStatus(reported)).isEqualTo("PAYMENT_REPORTED");

		runAt("2026-12-23T13:59:59.999999");
		assertThat(applicationStatus(reported)).isEqualTo("PAYMENT_REPORTED");

		runAt("2026-12-23T14:00");
		assertThat(applicationStatus(reported)).isEqualTo("EXPIRED");
		assertThat(jdbc.queryForObject("select payment_reported_at from match_application where id = ?",
				Timestamp.class, reported.getId())).isNotNull();
		assertThat(sent(match, "APPLICATION_EXPIRED")).containsExactly(
				new Row(member, "APPLICATION_EXPIRED", "입금 기한이 지나 신청이 만료됐어요", TIME_AND_PLACE,
						unpaid.getId(), null),
				new Row(payer, "APPLICATION_EXPIRED", "경기 전까지 입금을 확인하지 못해 신청이 만료됐어요", TIME_AND_PLACE,
						reported.getId(), null));
	}

	@ParameterizedTest
	@ValueSource(strings = {"2026-12-23T13:59:59.999999", "2026-12-23T14:00", "2026-12-26T09:30"})
	void expiresOverdueApplicationsLateAtTheirDueAndStillTellsApplicants(String processedAt) {
		var match = open(STARTS_AT);
		var pending = apply(match, member);
		var payer = member(Gender.MALE);
		var unpaid = awaitPayment(match, payer, OPENED_AT, seoul("2026-12-21T12:00"));

		runAt(processedAt);
		runAt(processedAt);

		assertThat(applicationStatus(pending)).isEqualTo("EXPIRED");
		assertThat(closedAt(pending)).isEqualTo(seoul("2026-12-23T12:00"));
		assertThat(applicationStatus(unpaid)).isEqualTo("EXPIRED");
		assertThat(closedAt(unpaid)).isEqualTo(seoul("2026-12-21T12:00"));
		assertThat(sent(match, "APPLICATION_EXPIRED")).containsExactly(
				new Row(member, "APPLICATION_EXPIRED", "호스트가 기한 안에 신청을 수락하지 않았어요", TIME_AND_PLACE,
						pending.getId(), null),
				new Row(payer, "APPLICATION_EXPIRED", "입금 기한이 지나 신청이 만료됐어요", TIME_AND_PLACE,
						unpaid.getId(), null));
	}

	@Test
	void expiresAReportedApplicationLateAtTheMatchStart() {
		var match = open(STARTS_AT);
		var reported = awaitPayment(match, member, OPENED_AT, seoul("2026-12-21T12:00"));
		reported.submitPaymentInfo("홍길동", "01012345678", OPENED_AT);
		reported.reportPayment(OPENED_AT);

		runAt("2026-12-26T09:30");

		assertThat(applicationStatus(reported)).isEqualTo("EXPIRED");
		assertThat(closedAt(reported)).isEqualTo(STARTS_AT);
		assertThat(sent(match, "APPLICATION_EXPIRED")).containsExactly(new Row(member, "APPLICATION_EXPIRED",
				"경기 전까지 입금을 확인하지 못해 신청이 만료됐어요", TIME_AND_PLACE, reported.getId(), null));
	}

	@ParameterizedTest
	@CsvSource({"2026-12-30T12:00, true", "2026-12-30T12:00:00.000001, false"})
	void listsAnApplicationExpiredLateForSevenDaysFromItsDue(String processedAt, boolean listed) {
		var application = apply(open(STARTS_AT), member);

		runAt(processedAt);

		assertThat(applicationStatus(application)).isEqualTo("EXPIRED");
		assertThat(participation.getMyClosedApplications(member.getId(), 0, 10).items())
				.extracting(MyMatchApplicationListItemResponse::closedAt)
				.isEqualTo(listed ? List.of(seoul("2026-12-23T12:00")) : List.of());
	}

	@Test
	void remindsThreeHoursBeforeThePaymentDueOnlyOnce() {
		var match = open(STARTS_AT);
		var application = awaitPayment(match, member, OPENED_AT, seoul("2026-12-21T12:00"));

		runAt("2026-12-21T08:59:59.999999");
		assertThat(sent(match, "PAYMENT_DUE_SOON")).isEmpty();

		runAt("2026-12-21T09:00");
		runAt("2026-12-21T09:01");

		assertThat(sent(match, "PAYMENT_DUE_SOON")).containsExactly(new Row(member, "PAYMENT_DUE_SOON",
				"입금하지 않으면 신청이 취소돼요", "12.21(월) 12:00까지 11,000원을 입금해 주세요.",
				application.getId(), null));
	}

	@Test
	void skipsThePaymentReminderWhenAcceptedWithinThreeHoursOfTheDueOrAlreadyReported() {
		var match = open(STARTS_AT);
		awaitPayment(match, member, seoul("2026-12-21T09:00:00.000001"), seoul("2026-12-21T12:00"));
		var reported = awaitPayment(match, member(Gender.MALE), OPENED_AT, seoul("2026-12-21T12:00"));
		reported.submitPaymentInfo("홍길동", "01012345678", OPENED_AT);
		reported.reportPayment(OPENED_AT);

		runAt("2026-12-21T10:00");

		assertThat(sent(match, "PAYMENT_DUE_SOON")).isEmpty();
		assertThat(paymentDueReminder.findDueMatchIdsByDedupeKey()).isEmpty();
	}

	@Test
	void holdsThePaymentReminderWhileTheSeatIsTaken() {
		var match = open(STARTS_AT);
		var waiting = awaitPayment(match, member(Gender.MALE), OPENED_AT, seoul("2026-12-21T12:00"));
		var seated = awaitPayment(match, member(Gender.MALE), OPENED_AT, seoul("2026-12-22T12:00"));
		seated.submitPaymentInfo("홍길동", "01012345678", OPENED_AT);
		seated.reportPayment(OPENED_AT);

		runAt("2026-12-21T09:00");
		assertThat(sent(match, "PAYMENT_DUE_SOON")).isEmpty();

		entityManager.find(MatchApplication.class, seated.getId()).rejectPaymentReport(seoul("2026-12-21T10:00"));
		runAt("2026-12-21T10:00");

		assertThat(sent(match, "PAYMENT_DUE_SOON")).extracting(Row::applicationId).containsExactly(waiting.getId());
	}

	@Test
	void remindsEveryoneTwentyFourHoursBeforeTheResultIsConfirmedOnlyOnce() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);
		apply(match, member(Gender.MALE));

		runAt("2026-12-25T15:59:59.999999");
		assertThat(sent(match, "MATCH_RESULT_REMINDER")).isEmpty();

		runAt("2026-12-25T16:00");
		runAt("2026-12-26T15:59");

		assertThat(sent(match, "MATCH_RESULT_REMINDER")).containsExactlyInAnyOrder(
				new Row(host, "MATCH_RESULT_REMINDER", "12.26(토) 16시까지 경기 결과를 입력해 주세요", TIME_AND_PLACE, null, null),
				new Row(member, "MATCH_RESULT_REMINDER", "12.26(토) 16시까지 경기 결과를 입력해 주세요", TIME_AND_PLACE, null, null));
	}

	@Test
	void warnsAboutThePointsOfARankedMatch() {
		var match = open(STARTS_AT);
		accept(match, member, OPENED_AT);
		entityManager.flush();
		jdbc.update("update match set ranked = true where id = ?", match.getId());

		runAt("2026-12-25T16:00");

		assertThat(sent(match, "MATCH_RESULT_REMINDER")).hasSize(2).extracting(Row::body)
				.containsOnly(TIME_AND_PLACE + " · 입력하지 않으면 포인트가 없어요");
	}

	@Test
	void remindsLateButNeverOnceTheResultIsConfirmed() {
		var late = open(STARTS_AT);
		accept(late, member, OPENED_AT);
		var confirmed = open(STARTS_AT.minus(Duration.ofHours(1)));
		accept(confirmed, member, OPENED_AT);

		runAt("2026-12-26T15:00");

		assertThat(sent(late, "MATCH_RESULT_REMINDER")).hasSize(2).extracting(Row::title)
				.containsOnly("12.26(토) 16시까지 경기 결과를 입력해 주세요");
		assertThat(resultReminder.findDueMatchIdsByDedupeKey()).doesNotContainValue(confirmed.getId());
		resultReminder.send(confirmed.getId());
		assertThat(sent(confirmed, "MATCH_RESULT_REMINDER")).isEmpty();
	}

	@Test
	void sendsNoResultReminderWhenThereIsAGameOrNoResultToRecord() {
		var recorded = open(STARTS_AT);
		accept(recorded, member, OPENED_AT);
		entityManager.persist(new MatchGame(recorded, Map.of(host.getId(), MatchGameOutcome.WIN,
				member.getId(), MatchGameOutcome.LOSS), null, null, host));
		var canceled = open(STARTS_AT);
		accept(canceled, member, OPENED_AT);
		canceled.cancel(MatchCancelReason.WEATHER, null, OPENED_AT);
		var alone = open(STARTS_AT);
		apply(alone, member);

		at("2026-12-25T16:00");
		assertThat(resultReminder.findDueMatchIdsByDedupeKey()).isEmpty();
		resultReminder.send(recorded.getId());

		assertThat(sent(recorded, "MATCH_RESULT_REMINDER")).isEmpty();
	}

	@Test
	void findsWhatWasSentAmongAnyNumberOfKeys() {
		var match = open(STARTS_AT);
		runAt("2026-12-23T10:00");
		String sent = "MATCH_UNDER_CAPACITY:%d:%d:2026-12-23T05:00:00Z".formatted(match.getId(), host.getId());
		String[] keys = Stream.concat(Stream.of(sent), IntStream.range(0, 70_000).mapToObj(i -> "없는 키:" + i))
				.toArray(String[]::new);

		assertThat(notifications.findSavedDedupeKeys(keys)).containsExactly(sent);
	}

	private record Row(Long recipientId, String type, String title, String body, Long applicationId, Long proposalId) {

		private Row(User recipient, String type, String title, String body, Long applicationId, Long proposalId) {
			this(recipient.getId(), type, title, body, applicationId, proposalId);
		}
	}

	private List<Row> sent(Match match, String type) {
		return jdbc.query("select * from notification where match_id = ? and type = ? order by id",
				(row, index) -> new Row(row.getLong("recipient_user_id"), row.getString("type"), row.getString("title"),
						row.getString("body"), row.getObject("match_application_id", Long.class),
						row.getObject("match_proposal_id", Long.class)), match.getId(), type);
	}

	private List<String> reminders(Match match, User recipient) {
		return sent(match, "MATCH_REMINDER").stream().filter(row -> row.recipientId().equals(recipient.getId()))
				.map(Row::title).toList();
	}

	private void runAt(String time) {
		at(time);
		job.run();
		expiryJob.run();
	}

	private void at(String time) {
		now.set(seoul(time));
		entityManager.flush();
		entityManager.clear();
	}

	private MatchApplication accept(Match match, User applicant, Instant acceptedAt) {
		var application = apply(match, applicant);
		EntityFixtures.confirm(application, acceptedAt);
		return application;
	}

	private MatchApplication awaitPayment(Match match, User applicant, Instant acceptedAt, Instant paymentDueAt) {
		var application = apply(match, applicant);
		application.accept(acceptedAt, paymentDueAt);
		return application;
	}

	private String applicationStatus(MatchApplication application) {
		entityManager.flush();
		return jdbc.queryForObject("select status from match_application where id = ?", String.class,
				application.getId());
	}

	private Instant closedAt(MatchApplication application) {
		return jdbc.queryForObject("select closed_at from match_application where id = ?", Timestamp.class,
				application.getId()).toInstant();
	}

	private MatchApplication apply(Match match, User applicant) {
		var application = MatchApplication.create(match, applicant, OPENED_AT,
				match.getCourtSlot().getStartsAt().minus(Duration.ofHours(2)));
		entityManager.persist(application);
		return application;
	}

	private MatchProposal propose(Match match, User recipient, Instant replyDueAt) {
		var proposal = MatchProposal.create(entityManager.getReference(Match.class, match.getId()),
				entityManager.getReference(User.class, recipient.getId()), null, replyDueAt);
		entityManager.persist(proposal);
		return proposal;
	}

	private String proposalStatus(MatchProposal proposal) {
		return jdbc.queryForObject("select status from match_proposal where id = ?", String.class, proposal.getId());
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
				.recruitmentDeadline(startsAt.minus(Duration.ofHours(2))).build();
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
