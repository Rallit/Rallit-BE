package com.rallit.domain.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.hamcrest.Matcher;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class NotificationListIntegrationTest extends IntegrationTestSupport {

	private static final String LIST = "/api/v1/users/me/notifications";
	private static final Instant NOW = Instant.parse("2026-12-20T03:00:00Z");
	private static final Instant STARTS_AT = Instant.parse("2026-12-23T05:00:00Z");

	@Autowired private MockMvc mvc;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private EntityManager entityManager;
	@Autowired private AreaRepository areas;
	@Autowired private TokenSessionService sessions;
	@MockitoBean private Clock clock;

	private final AtomicReference<Instant> now = new AtomicReference<>(NOW);
	private User me;
	private User other;

	@BeforeEach
	void setUp() {
		when(clock.instant()).thenAnswer(call -> now.get());
		me = member();
		other = member();
	}

	@Test
	void showsWhatTheScreenNeedsForEachNotification() throws Exception {
		registerPhoto(me);
		registerPhoto(other);
		var hosted = open(me);
		var joined = open(other);
		var received = application(hosted, other);
		var mine = application(joined, me);
		var proposal = proposal(joined, me);
		long first = add(NotificationType.APPLICATION_RECEIVED, me, received, NOW.minusSeconds(120));
		long second = add(NotificationType.APPLICATION_ACCEPTED, me, mine, NOW.minusSeconds(60));
		long third = add(NotificationType.PROPOSAL_RECEIVED, me, proposal, NOW);

		list(me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[*].notificationId", ids(third, second, first)))
				.andExpect(jsonPath("$.result.items[*].type",
						contains("PROPOSAL_RECEIVED", "APPLICATION_ACCEPTED", "APPLICATION_RECEIVED")))
				.andExpect(jsonPath("$.result.items[*].category", contains("PARTICIPATING", "PARTICIPATING", "HOSTING")))
				.andExpect(jsonPath("$.result.items[2].title").value("제목"))
				.andExpect(jsonPath("$.result.items[2].body").value("본문"))
				.andExpect(jsonPath("$.result.items[2].createdAt").value(NOW.minusSeconds(120).toString()))
				.andExpect(jsonPath("$.result.items[2].read").value(false))
				.andExpect(jsonPath("$.result.items[2].profileImageUrl").value(photoOf(other)))
				.andExpect(jsonPath("$.result.items[2].matchId").value(hosted.getId()))
				.andExpect(jsonPath("$.result.items[2].applicationId").value(received.getId()))
				.andExpect(jsonPath("$.result.items[2].proposalId").value(nullValue()))
				.andExpect(jsonPath("$.result.items[1].profileImageUrl").value(photoOf(other)))
				.andExpect(jsonPath("$.result.items[1].applicationId").value(mine.getId()))
				.andExpect(jsonPath("$.result.items[0].profileImageUrl").value(photoOf(other)))
				.andExpect(jsonPath("$.result.items[0].matchId").value(joined.getId()))
				.andExpect(jsonPath("$.result.items[0].applicationId").value(nullValue()))
				.andExpect(jsonPath("$.result.items[0].proposalId").value(proposal.getId()));
	}

	@Test
	void showsTheMemberWhoRejectedMyProposal() throws Exception {
		registerPhoto(other);
		add(NotificationType.PROPOSAL_REJECTED, me, proposal(open(me), other), NOW);

		list(me).andExpect(jsonPath("$.result.items[0].category").value("HOSTING"))
				.andExpect(jsonPath("$.result.items[0].profileImageUrl").value(photoOf(other)));
	}

	@Test
	void leavesTheImageEmptyWithoutAPhotoAndForAConfirmedMatch() throws Exception {
		add(NotificationType.APPLICATION_ACCEPTED, me, application(open(other), me), NOW.minusSeconds(1));
		var photographed = member();
		registerPhoto(photographed);
		add(NotificationType.MATCH_CONFIRMED, me, application(open(photographed), me), NOW);

		list(me).andExpect(jsonPath("$.result.items[*].type", contains("MATCH_CONFIRMED", "APPLICATION_ACCEPTED")))
				.andExpect(jsonPath("$.result.items[*].profileImageUrl", contains(nullValue(), nullValue())));
	}

	@Test
	void leavesTheImageEmptyWhenAHostNotificationIsNotAboutOneMember() throws Exception {
		registerPhoto(me);
		var hosted = open(me);
		addReminder(me, hosted, null);

		list(me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].category").value("HOSTING"))
				.andExpect(jsonPath("$.result.items[0].profileImageUrl").value(nullValue()))
				.andExpect(jsonPath("$.result.items[0].matchId").value(hosted.getId()))
				.andExpect(jsonPath("$.result.items[0].applicationId").value(nullValue()))
				.andExpect(jsonPath("$.result.items[0].proposalId").value(nullValue()));
	}

	@Test
	void showsTheHostOnAParticipantsReminder() throws Exception {
		registerPhoto(other);
		var joined = open(other);
		var application = application(joined, me);
		addReminder(me, joined, application);

		list(me).andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items[0].category").value("PARTICIPATING"))
				.andExpect(jsonPath("$.result.items[0].profileImageUrl").value(photoOf(other)))
				.andExpect(jsonPath("$.result.items[0].matchId").value(joined.getId()))
				.andExpect(jsonPath("$.result.items[0].applicationId").value(application.getId()));
	}

	@Test
	void showsOnlyMyNotifications() throws Exception {
		var application = application(open(other), me);
		long mine = add(NotificationType.APPLICATION_ACCEPTED, me, application, NOW);
		add(NotificationType.APPLICATION_RECEIVED, other, application, NOW);

		list(me).andExpect(jsonPath("$.result.items[*].notificationId", ids(mine)))
				.andExpect(jsonPath("$.result.totalElements").value(1));
	}

	@Test
	void filtersByCategoryAndUnread() throws Exception {
		long readHosting = add(NotificationType.APPLICATION_RECEIVED, me, application(open(me), other), NOW.minusSeconds(3));
		long hosting = add(NotificationType.APPLICATION_RECEIVED, me, application(open(me), other), NOW.minusSeconds(2));
		long participating = add(NotificationType.APPLICATION_ACCEPTED, me, application(open(other), me), NOW.minusSeconds(1));
		read(me, readHosting).andExpect(status().isOk());

		expectIds(list(me), participating, hosting, readHosting);
		expectIds(list(me, "category", "HOSTING"), hosting, readHosting);
		expectIds(list(me, "category", "PARTICIPATING"), participating);
		expectIds(list(me, "unreadOnly", "true"), participating, hosting);
		expectIds(list(me, "category", "HOSTING", "unreadOnly", "true"), hosting);
		list(me, "category", "RECOMMENDED").andExpect(status().isOk())
				.andExpect(jsonPath("$.result.items").isEmpty())
				.andExpect(jsonPath("$.result.totalElements").value(0));
	}

	@Test
	void showsNotificationsFromThirtySeoulDaysAgo() throws Exception {
		Instant firstShown = Instant.parse("2026-11-19T15:00:00Z");
		add(NotificationType.APPLICATION_ACCEPTED, me, application(open(other), me), firstShown.minusMillis(1));
		long shown = add(NotificationType.APPLICATION_ACCEPTED, me, application(open(other), me), firstShown);

		now.set(Instant.parse("2026-12-20T14:59:59.999Z"));
		expectIds(list(me), shown);
		now.set(Instant.parse("2026-12-20T15:00:00Z"));
		expectIds(list(me));
		assertThat(jdbc.queryForObject("select count(*) from notification where recipient_user_id = ?", Long.class,
				me.getId())).isEqualTo(2);
	}

	@Test
	void hidesAReceivedProposalOnceItsReplyIsDue() throws Exception {
		long application = add(NotificationType.APPLICATION_ACCEPTED, me, application(open(other), me), NOW.minusSeconds(1));
		var proposal = proposal(open(other), me);
		long received = add(NotificationType.PROPOSAL_RECEIVED, me, proposal, NOW);

		now.set(proposal.getReplyDueAt().minusMillis(1));
		expectIds(list(me), received, application);
		now.set(proposal.getReplyDueAt());
		expectIds(list(me), application);
		list(me, "size", "1").andExpect(jsonPath("$.result.items[*].notificationId", ids(application)))
				.andExpect(jsonPath("$.result.hasNext").value(false))
				.andExpect(jsonPath("$.result.totalElements").value(1));
	}

	@Test
	void hidesAReceivedProposalExpiredBeforeItsReplyWasDue() throws Exception {
		var proposal = proposal(open(other), me);
		add(NotificationType.PROPOSAL_RECEIVED, me, proposal, NOW);
		proposal.expire(NOW);

		expectIds(list(me));
	}

	@Test
	void keepsAnsweredProposalsAndTheHostsExpiryNoticeAfterTheReplyIsDue() throws Exception {
		var accepted = proposal(open(other), me);
		var rejected = proposal(open(other), me);
		long acceptedId = add(NotificationType.PROPOSAL_RECEIVED, me, accepted, NOW.minusSeconds(1));
		long rejectedId = add(NotificationType.PROPOSAL_RECEIVED, me, rejected, NOW);
		accepted.accept(NOW);
		rejected.reject(NOW);
		var unanswered = proposal(open(other), me);
		long expiredId = add(NotificationType.PROPOSAL_EXPIRED, other, unanswered, unanswered.getReplyDueAt());

		now.set(unanswered.getReplyDueAt());
		expectIds(list(me), rejectedId, acceptedId);
		expectIds(list(other), expiredId);
	}

	@Test
	void pagesFromTheLatestAndBreaksTiesById() throws Exception {
		long first = add(NotificationType.APPLICATION_ACCEPTED, me, application(open(other), me), NOW);
		long second = add(NotificationType.APPLICATION_ACCEPTED, me, application(open(other), me), NOW);
		long third = add(NotificationType.APPLICATION_ACCEPTED, me, application(open(other), me), NOW);

		list(me, "size", "2").andExpect(jsonPath("$.result.items[*].notificationId", ids(third, second)))
				.andExpect(jsonPath("$.result.hasNext").value(true))
				.andExpect(jsonPath("$.result.totalElements").value(3));
		list(me, "size", "2", "page", "1").andExpect(jsonPath("$.result.items[*].notificationId", ids(first)))
				.andExpect(jsonPath("$.result.hasNext").value(false));
		list(me, "page", "5").andExpect(status().isOk()).andExpect(jsonPath("$.result.items").isEmpty());
	}

	@Test
	void rejectsInvalidConditions() throws Exception {
		for (String[] invalid : new String[][] {{"page", "-1"}, {"page", "10001"}, {"size", "0"}, {"size", "51"},
				{"category", "UNKNOWN"}, {"unreadOnly", "maybe"}}) {
			list(me, invalid).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("COMMON400"));
		}
	}

	@Test
	void keepsTheFirstReadTime() throws Exception {
		long id = add(NotificationType.APPLICATION_ACCEPTED, me, application(open(other), me), NOW);

		read(me, id).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("COMMON200"));
		now.set(NOW.plusSeconds(60));
		read(me, id).andExpect(status().isOk());

		assertThat(readAt(id)).isEqualTo(Timestamp.from(NOW));
		list(me).andExpect(jsonPath("$.result.items[0].read").value(true));
	}

	@Test
	void hidesOtherMembersNotifications() throws Exception {
		long id = add(NotificationType.APPLICATION_ACCEPTED, me, application(open(other), me), NOW);

		read(other, id).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOTIFICATION_NOT_FOUND"));
		read(me, Long.MAX_VALUE).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOTIFICATION_NOT_FOUND"));

		assertThat(readAt(id)).isNull();
	}

	@Test
	void requiresLogin() throws Exception {
		mvc.perform(get(LIST)).andExpect(status().isUnauthorized());
		mvc.perform(put("/api/v1/notifications/1/read")).andExpect(status().isUnauthorized());
	}

	@Test
	void usesTheSameNumberOfQueriesForMoreNotifications() throws Exception {
		addOneOfEach();
		long three = countQueries(3);

		addOneOfEach();
		addOneOfEach();

		assertThat(countQueries(9)).isEqualTo(three);
	}

	private void addOneOfEach() {
		add(NotificationType.APPLICATION_RECEIVED, me, application(open(me), member()), NOW);
		add(NotificationType.APPLICATION_ACCEPTED, me, application(open(member()), me), NOW);
		add(NotificationType.PROPOSAL_REJECTED, me, proposal(open(me), member()), NOW);
	}

	private long countQueries(int expectedItems) throws Exception {
		String auth = bearer(me);
		var statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		try {
			statistics.clear();
			mvc.perform(get(LIST).header("Authorization", auth)).andExpect(status().isOk())
					.andExpect(jsonPath("$.result.items.length()").value(expectedItems));
			return statistics.getPrepareStatementCount();
		} finally {
			statistics.setStatisticsEnabled(false);
		}
	}

	private static void expectIds(ResultActions response, long... notificationIds) throws Exception {
		response.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.totalElements").value(notificationIds.length))
				.andExpect(jsonPath("$.result.items.length()").value(notificationIds.length));
		for (int i = 0; i < notificationIds.length; i++) {
			response.andExpect(jsonPath("$.result.items[" + i + "].notificationId").value(notificationIds[i]));
		}
	}

	private static Matcher<Iterable<? extends Integer>> ids(long... notificationIds) {
		return contains(Arrays.stream(notificationIds).mapToObj(id -> (int) id).toArray(Integer[]::new));
	}

	private ResultActions list(User viewer, String... params) throws Exception {
		var request = get(LIST).header("Authorization", bearer(viewer));
		for (int i = 0; i < params.length; i += 2) {
			request.param(params[i], params[i + 1]);
		}
		return mvc.perform(request);
	}

	private ResultActions read(User viewer, long notificationId) throws Exception {
		return mvc.perform(put("/api/v1/notifications/" + notificationId + "/read")
				.header("Authorization", bearer(viewer)));
	}

	private Timestamp readAt(long notificationId) {
		return jdbc.queryForObject("select read_at from notification where id = ?", Timestamp.class, notificationId);
	}

	private long add(NotificationType type, User recipient, MatchApplication application, Instant createdAt) {
		return save(Notification.of(type, recipient, application, "제목", "본문"), createdAt);
	}

	private long add(NotificationType type, User recipient, MatchProposal proposal, Instant createdAt) {
		return save(Notification.of(type, recipient, proposal, "제목", "본문"), createdAt);
	}

	private void addReminder(User recipient, Match match, MatchApplication application) {
		save(Notification.of(NotificationType.MATCH_REMINDER, recipient, match, application, "내일 14시", "장충 테니스장",
				"reminder"), NOW);
	}

	private long save(Notification notification, Instant createdAt) {
		entityManager.persist(notification);
		entityManager.flush();
		jdbc.update("update notification set created_at = ? where id = ?", Timestamp.from(createdAt), notification.getId());
		return notification.getId();
	}

	private MatchApplication application(Match match, User applicant) {
		var application = EntityFixtures.matchApplication(match, applicant);
		entityManager.persist(application);
		return application;
	}

	private MatchProposal proposal(Match match, User recipient) {
		var proposal = MatchProposal.create(match, recipient, null, NOW.plus(Duration.ofHours(24)));
		entityManager.persist(proposal);
		return proposal;
	}

	private Match open(User host) {
		var court = Court.builder().area(areas.findByCode("11440").orElseThrow()).name("장충 테니스장").address("서울특별시")
				.latitude(new BigDecimal("37.560")).longitude(new BigDecimal("126.900")).build();
		entityManager.persist(court);
		var slot = EntityFixtures.courtSlot(court, host, UUID.randomUUID().toString().substring(0, 8), STARTS_AT);
		entityManager.persist(slot);
		var match = Match.builder().courtSlot(slot).host(host).matchTypes(Set.of(MatchType.DOUBLES))
				.maleRecruitCount(2).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(STARTS_AT.minus(Duration.ofHours(2))).build();
		entityManager.persist(match);
		return match;
	}

	private void registerPhoto(User user) {
		entityManager.flush();
		jdbc.update("update users set profile_image_key = ? where id = ?", "profiles/" + user.getId(), user.getId());
		entityManager.refresh(user);
	}

	private static String photoOf(User user) {
		return "/api/v1/users/" + user.getId() + "/profile-image";
	}

	private User member() {
		var user = EntityFixtures.user(entityManager, "알림" + UUID.randomUUID().toString().substring(0, 8), Gender.MALE);
		entityManager.persist(user);
		return user;
	}

	private String bearer(User user) {
		entityManager.flush();
		entityManager.clear();
		return "Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken();
	}
}
