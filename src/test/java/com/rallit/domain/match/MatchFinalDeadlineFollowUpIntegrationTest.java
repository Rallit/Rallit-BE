package com.rallit.domain.match;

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

import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.dto.response.MatchApplicationDetailResponse.ExpirationInfo;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchApplicationExpireReason;
import com.rallit.domain.match.enums.MatchCancelReason;
import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.service.MatchApplicationService;
import com.rallit.domain.match.service.MatchCancellationService;
import com.rallit.domain.match.service.MatchFinalDeadlineFollowUp;
import com.rallit.domain.match.service.MatchFinalDeadlineFollowUpJob;
import com.rallit.domain.notification.service.ProposalExpiry;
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
class MatchFinalDeadlineFollowUpIntegrationTest extends IntegrationTestSupport {

	private static final Instant OPENED_AT = seoul("2026-12-20T12:00");
	private static final Instant STARTS_AT = seoul("2026-12-23T14:00");
	private static final String TIME_AND_PLACE = "12.23(수) 14시 · 장충 테니스장";

	@Autowired private MatchFinalDeadlineFollowUpJob job;
	@Autowired private MatchFinalDeadlineFollowUp followUp;
	@Autowired private MatchCancellationService cancellations;
	@Autowired private MatchApplicationService applications;
	@Autowired private ProposalExpiry proposalExpiry;
	@Autowired private ScheduledNotificationJob notificationJob;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@MockitoBean private Clock clock;

	private final AtomicReference<Instant> now = new AtomicReference<>(OPENED_AT);
	private Court court;
	private User host;

	@BeforeEach
	void setUp() {
		when(clock.instant()).thenAnswer(call -> now.get());
		court = Court.builder().name("장충 테니스장").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		host = member(Gender.MALE);
	}

	@Test
	void confirmsWithCurrentPlayersOnceTwoHoursBeforeTheStart() {
		var match = open();
		var participant = member(Gender.FEMALE);
		var confirmed = confirm(match, participant);
		var reported = reportPayment(match, member(Gender.MALE));
		var proposal = propose(match, member(Gender.FEMALE));

		runAt("2026-12-23T11:59:59.999999");
		assertThat(matchRow(match)).containsEntry("status", "RECRUITING");
		assertThat(applicationRow(reported)).containsEntry("status", "PAYMENT_REPORTED");

		runAt("2026-12-23T12:00");
		runAt("2026-12-23T12:01");

		assertThat(matchRow(match)).containsEntry("status", "CONFIRMED")
				.containsEntry("confirmation_type", "CURRENT_PLAYERS");
		assertThat(instant(matchRow(match), "confirmed_at")).isEqualTo(seoul("2026-12-23T12:00"));
		assertThat(applicationRow(confirmed)).containsEntry("status", "CONFIRMED");
		assertThat(applicationRow(reported)).containsEntry("status", "PAYMENT_REPORTED");
		assertThat(proposalStatus(proposal)).isEqualTo(MatchProposalStatus.EXPIRED);
		assertThat(sent(match)).containsExactly(
				new Row(participant, "MATCH_CONFIRMED", "매치가 확정됐어요", confirmed.getId()),
				new Row(host, "MATCH_CONFIRMED", "경기 2시간 전이라 지금 인원으로 매치가 확정됐어요", null));
	}

	@Test
	void confirmsTheMatchWhenOnlyAReportedPaymentHoldsASeat() {
		var match = open();
		var reported = reportPayment(match, member(Gender.MALE));

		runAt("2026-12-23T12:00");

		assertThat(matchRow(match)).containsEntry("status", "CONFIRMED")
				.containsEntry("confirmation_type", "CURRENT_PLAYERS");
		assertThat(applicationRow(reported)).containsEntry("status", "PAYMENT_REPORTED");
		assertThat(sent(match)).containsExactly(
				new Row(host, "MATCH_CONFIRMED", "경기 2시간 전이라 지금 인원으로 매치가 확정됐어요", null));
	}

	@Test
	void cancelsTheMatchWhenNoOneHoldsASeatTwoHoursBeforeTheStart() {
		var match = open();
		var payer = member(Gender.MALE);
		var unpaid = apply(match, payer);
		unpaid.accept(OPENED_AT, seoul("2026-12-23T12:00"));

		runAt("2026-12-23T12:00");
		runAt("2026-12-23T12:01");

		assertThat(matchRow(match)).containsEntry("status", "CANCELED")
				.containsEntry("cancel_reason", "NOT_ENOUGH_PLAYERS").containsEntry("confirmed_at", null);
		assertThat(instant(matchRow(match), "canceled_at")).isEqualTo(seoul("2026-12-23T12:00"));
		assertThat(applicationRow(unpaid)).containsEntry("status", "EXPIRED").containsEntry("cancel_reason", null)
				.containsEntry("expire_reason", "PAYMENT_DUE_PASSED");
		assertThat(sent(match)).containsExactly(
				new Row(payer, "APPLICATION_EXPIRED", "입금 기한이 지나 신청이 만료됐어요", unpaid.getId()),
				new Row(host, "MATCH_CANCELED", "경기 2시간 전까지 확정된 참가자가 없어 매치가 취소됐어요", null));
	}

	@Test
	void treatsAnExtendedRecruitmentLikeNoChoice() {
		var match = open();
		confirm(match, member(Gender.FEMALE));
		match.extendRecruitment(0, 1, seoul("2026-12-22T15:00"));

		runAt("2026-12-23T12:00");

		assertThat(matchRow(match)).containsEntry("status", "CONFIRMED");
	}

	@Test
	void keepsTheReasonOfAnApplicationThatIsAlreadyOverdue() {
		var match = open();
		confirm(match, member(Gender.FEMALE));
		var applicant = member(Gender.MALE);
		var pending = MatchApplication.create(match, applicant, OPENED_AT, seoul("2026-12-23T12:00"));
		entityManager.persist(pending);

		runAt("2026-12-23T12:00");

		assertThat(applicationRow(pending)).containsEntry("status", "EXPIRED")
				.containsEntry("expire_reason", "ACCEPT_DUE_PASSED");
		assertThat(sent(match)).first().isEqualTo(new Row(applicant, "APPLICATION_EXPIRED",
				"호스트가 기한 안에 신청을 수락하지 않았어요", pending.getId()));
	}

	@Test
	void letsTheHostCancelTheConfirmedMatchBeforeTheStart() {
		var match = open();
		var confirmed = confirm(match, member(Gender.FEMALE));
		runAt("2026-12-23T12:00");

		cancellations.cancelByHost(host.getId(), match.getId(), new MatchCancelRequest(MatchCancelReason.WEATHER, null));

		assertThat(matchRow(match)).containsEntry("status", "CANCELED").containsEntry("cancel_reason", "WEATHER");
		assertThat(applicationRow(confirmed)).containsEntry("cancel_reason", "MATCH_CANCELED");
	}

	@Test
	void checksTheTimeAgainBeforeProcessing() {
		var match = open();
		var reported = reportPayment(match, member(Gender.MALE));

		at("2026-12-23T11:59:59.999999");
		assertThat(followUp.findDueMatchIds()).doesNotContain(match.getId());
		followUp.process(match.getId());

		assertThat(matchRow(match)).containsEntry("status", "RECRUITING");
		assertThat(applicationRow(reported)).containsEntry("status", "PAYMENT_REPORTED");
		assertThat(sent(match)).isEmpty();
	}

	@Test
	void confirmsAMatchThatStartedBeforeTheFollowUpRan() {
		var match = open();
		var participant = member(Gender.FEMALE);
		var confirmed = confirm(match, participant);

		runAt("2026-12-23T16:30");

		assertThat(matchRow(match)).containsEntry("status", "CONFIRMED")
				.containsEntry("confirmation_type", "CURRENT_PLAYERS");
		assertThat(instant(matchRow(match), "confirmed_at")).isEqualTo(seoul("2026-12-23T16:30"));
		assertThat(sent(match)).containsExactly(
				new Row(participant, "MATCH_CONFIRMED", "매치가 확정됐어요", confirmed.getId()),
				new Row(host, "MATCH_CONFIRMED", "경기 2시간 전이라 지금 인원으로 매치가 확정됐어요", null));
	}

	@Test
	void cancelsAMatchThatStartedBeforeTheFollowUpRan() {
		var match = open();
		var payer = member(Gender.MALE);
		var reported = reportPayment(match, payer);
		var proposal = propose(match, member(Gender.FEMALE));

		runAt("2026-12-23T14:00");
		runAt("2026-12-23T14:01");

		assertThat(matchRow(match)).containsEntry("status", "CANCELED")
				.containsEntry("cancel_reason", "NOT_ENOUGH_PLAYERS");
		assertThat(instant(matchRow(match), "canceled_at")).isEqualTo(seoul("2026-12-23T14:00"));
		assertThat(applicationRow(reported)).containsEntry("status", "EXPIRED").containsEntry("cancel_reason", null)
				.containsEntry("expire_reason", "MATCH_STARTED");
		assertThat(applications.getApplication(payer.getId(), reported.getId()).expiration()).isEqualTo(
				new ExpirationInfo(MatchApplicationExpireReason.MATCH_STARTED, seoul("2026-12-23T14:00"), OPENED_AT));
		assertThat(proposalStatus(proposal)).isEqualTo(MatchProposalStatus.EXPIRED);
		assertThat(sent(match)).containsExactly(
				new Row(payer, "APPLICATION_EXPIRED", "경기 전까지 입금을 확인하지 못해 신청이 만료됐어요", reported.getId()),
				new Row(host, "MATCH_CANCELED", "경기 2시간 전까지 확정된 참가자가 없어 매치가 취소됐어요", null));
	}

	@Test
	void leavesTheOverdueProposalToTheProposalExpiryNotification() {
		var match = open();
		confirm(match, member(Gender.FEMALE));
		var proposal = propose(match, member(Gender.MALE));

		at("2026-12-23T12:00");
		var due = proposalExpiry.findDueMatchIdsByDedupeKey();
		job.run();
		due.values().forEach(proposalExpiry::send);
		notificationJob.run();

		assertThat(jdbc.queryForObject("select status from match_proposal where id = ?", String.class,
				proposal.getId())).isEqualTo("PENDING");
		assertThat(proposalStatus(proposal)).isEqualTo(MatchProposalStatus.EXPIRED);
		assertThat(sent(match)).filteredOn(row -> row.type().equals("PROPOSAL_EXPIRED"))
				.containsExactly(new Row(host, "PROPOSAL_EXPIRED", "보낸 제안의 답장 기한이 지났어요", null));
	}

	private record Row(Long recipientId, String type, String title, String body, Long applicationId) {

		private Row(User recipient, String type, String title, Long applicationId) {
			this(recipient.getId(), type, title, TIME_AND_PLACE, applicationId);
		}
	}

	private List<Row> sent(Match match) {
		return jdbc.query("select * from notification where match_id = ? order by id",
				(row, index) -> new Row(row.getLong("recipient_user_id"), row.getString("type"), row.getString("title"),
						row.getString("body"), row.getObject("match_application_id", Long.class)), match.getId());
	}

	private void runAt(String time) {
		at(time);
		job.run();
	}

	private void at(String time) {
		now.set(seoul(time));
		entityManager.flush();
		entityManager.clear();
	}

	private MatchProposalStatus proposalStatus(MatchProposal proposal) {
		entityManager.flush();
		entityManager.clear();
		return entityManager.find(MatchProposal.class, proposal.getId()).statusAt(now.get());
	}

	private Map<String, Object> matchRow(Match match) {
		entityManager.flush();
		return jdbc.queryForMap("select * from match where id = ?", match.getId());
	}

	private Map<String, Object> applicationRow(MatchApplication application) {
		entityManager.flush();
		return jdbc.queryForMap("select * from match_application where id = ?", application.getId());
	}

	private static Instant instant(Map<String, Object> row, String column) {
		return ((Timestamp) row.get(column)).toInstant();
	}

	private MatchApplication confirm(Match match, User applicant) {
		var application = apply(match, applicant);
		EntityFixtures.confirm(application, OPENED_AT);
		return application;
	}

	private MatchApplication reportPayment(Match match, User applicant) {
		var application = apply(match, applicant);
		application.accept(OPENED_AT, seoul("2026-12-21T12:00"));
		application.submitPaymentInfo("홍길동", "01012345678", OPENED_AT);
		application.reportPayment(OPENED_AT);
		return application;
	}

	private MatchApplication apply(Match match, User applicant) {
		var application = MatchApplication.create(match, applicant, OPENED_AT, STARTS_AT.minus(Duration.ofHours(2)));
		entityManager.persist(application);
		return application;
	}

	private MatchProposal propose(Match match, User recipient) {
		var proposal = MatchProposal.create(match, recipient, null, STARTS_AT.minus(Duration.ofHours(2)));
		entityManager.persist(proposal);
		return proposal;
	}

	private Match open() {
		var slot = EntityFixtures.courtSlot(court, host, UUID.randomUUID().toString().substring(0, 8), STARTS_AT);
		entityManager.persist(slot);
		var match = Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.DOUBLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(STARTS_AT.minus(Duration.ofHours(2))).build();
		entityManager.persist(match);
		return match;
	}

	private User member(Gender gender) {
		var user = EntityFixtures.user(entityManager, "마감" + UUID.randomUUID().toString().substring(0, 8), gender);
		entityManager.persist(user);
		return user;
	}

	private static Instant seoul(String time) {
		return LocalDateTime.parse(time).atZone(TimeConfig.SERVICE_ZONE).toInstant();
	}
}
