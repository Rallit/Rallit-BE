package com.rallit.domain.notification.repository;

import static com.rallit.support.EntityFixtures.MATCH_STARTS_AT;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@ActiveProfiles("test")
@Transactional
class NotificationRepositoryTest extends IntegrationTestSupport {

	private static final Instant NOW = Instant.parse("2026-11-10T01:02:03.123456Z");

	@Autowired private NotificationRepository notifications;
	@Autowired private EntityManager entityManager;

	private User host;
	private MatchApplication application;
	private MatchProposal proposal;

	@BeforeEach
	void setUp() {
		host = EntityFixtures.user(entityManager, "알림호스트", Gender.MALE);
		var member = EntityFixtures.user(entityManager, "알림상대", Gender.FEMALE);
		var court = EntityFixtures.court();
		var slot = EntityFixtures.courtSlot(court, host, "3", MATCH_STARTS_AT);
		var match = EntityFixtures.match(slot, host);
		application = EntityFixtures.matchApplication(match, member);
		proposal = MatchProposal.create(match, member, null, MATCH_STARTS_AT);
		for (var entity : new Object[] {host, member, court, slot, match, application, proposal}) {
			entityManager.persist(entity);
		}
	}

	@Test
	void savesAnUnreadNotificationWithItsReferences() {
		assertThat(notifications.saveIfAbsent(received("신청"), NOW)).isEqualTo(1);
		assertThat(notifications.saveIfAbsent(rejected(), NOW)).isEqualTo(1);
		entityManager.clear();

		assertThat(notifications.findAll()).satisfiesExactlyInAnyOrder(found -> {
			assertThat(found.getType()).isEqualTo(NotificationType.APPLICATION_RECEIVED);
			assertThat(found.getRecipient().getId()).isEqualTo(host.getId());
			assertThat(found.getMatch().getId()).isEqualTo(application.getMatch().getId());
			assertThat(found.getApplication().getId()).isEqualTo(application.getId());
			assertThat(found.getProposal()).isNull();
			assertThat(found.getTitle()).isEqualTo("신청");
			assertThat(found.getBody()).isEqualTo("본문");
			assertThat(found.getReadAt()).isNull();
			assertThat(found.getCreatedAt()).isEqualTo(NOW);
			assertThat(found.getUpdatedAt()).isEqualTo(NOW);
		}, found -> {
			assertThat(found.getApplication()).isNull();
			assertThat(found.getProposal().getId()).isEqualTo(proposal.getId());
			assertThat(found.getMatch().getId()).isEqualTo(proposal.getMatch().getId());
		});
	}

	@Test
	void keepsTheFirstNotificationForTheSameEventAndTheTransactionUsable() {
		notifications.saveIfAbsent(received("처음"), NOW);

		assertThat(notifications.saveIfAbsent(received("다시"), NOW.plusSeconds(1))).isZero();

		assertThat(notifications.findAll()).singleElement()
				.satisfies(found -> assertThat(found.getTitle()).isEqualTo("처음"));
	}

	@Test
	void deletesOnlyTheNotificationWithTheKey() {
		notifications.saveIfAbsent(received("신청"), NOW);
		notifications.saveIfAbsent(rejected(), NOW);

		assertThat(notifications.deleteByDedupeKey(
				Notification.dedupeKey(NotificationType.PROPOSAL_REJECTED, proposal.getId()))).isEqualTo(1);

		assertThat(notifications.findAll()).singleElement()
				.satisfies(found -> assertThat(found.getType()).isEqualTo(NotificationType.APPLICATION_RECEIVED));
	}

	private Notification received(String title) {
		return Notification.of(NotificationType.APPLICATION_RECEIVED, host, application, title, "본문");
	}

	private Notification rejected() {
		return Notification.of(NotificationType.PROPOSAL_REJECTED, host, proposal, "거절", "본문");
	}
}
