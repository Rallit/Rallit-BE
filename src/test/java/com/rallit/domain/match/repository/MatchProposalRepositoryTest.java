package com.rallit.domain.match.repository;

import static com.rallit.support.EntityFixtures.MATCH_STARTS_AT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.court.repository.CourtSlotRepository;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@ActiveProfiles("test")
@Transactional
class MatchProposalRepositoryTest extends IntegrationTestSupport {

	private static final Instant REPLY_DUE_AT = MATCH_STARTS_AT.minus(Duration.ofDays(2));

	@Autowired private UserRepository users;
	@Autowired private CourtRepository courts;
	@Autowired private CourtSlotRepository courtSlots;
	@Autowired private MatchRepository matches;
	@Autowired private MatchProposalRepository proposals;
	@Autowired private EntityManager entityManager;
	@Autowired private JdbcTemplate jdbc;

	private Match match;
	private User recipient;

	@BeforeEach
	void setUp() {
		var host = users.save(EntityFixtures.user(entityManager, "제안호스트", Gender.MALE));
		var court = courts.save(EntityFixtures.court());
		var slot = courtSlots.save(EntityFixtures.courtSlot(court, host, "3", MATCH_STARTS_AT));
		match = matches.save(EntityFixtures.match(slot, host));
		recipient = users.save(EntityFixtures.user(entityManager, "제안상대", Gender.FEMALE));
	}

	@Test
	void savesProposalAsPending() {
		var saved = proposals.saveAndFlush(MatchProposal.create(match, recipient, "캔볼 포함입니다", REPLY_DUE_AT));
		entityManager.clear();

		var found = proposals.findById(saved.getId()).orElseThrow();

		assertThat(found.getMatch().getId()).isEqualTo(match.getId());
		assertThat(found.getRecipient().getId()).isEqualTo(recipient.getId());
		assertThat(found.getMessage()).isEqualTo("캔볼 포함입니다");
		assertThat(found.getStatus()).isEqualTo(MatchProposalStatus.PENDING);
		assertThat(found.getReplyDueAt()).isEqualTo(REPLY_DUE_AT);
		assertThat(found.getRespondedAt()).isNull();
	}

	@ParameterizedTest
	@EnumSource(value = MatchProposalStatus.class, names = {"PENDING", "REJECTED"})
	void rejectsAnotherProposalWhileTheLastOneIsWaitingOrRejected(MatchProposalStatus status) {
		propose(recipient, status);

		assertThatThrownBy(() -> propose(recipient, MatchProposalStatus.PENDING))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("uk_match_proposal_active");
	}

	@ParameterizedTest
	@EnumSource(value = MatchProposalStatus.class, names = {"ACCEPTED", "EXPIRED"})
	void allowsProposingAgainAfterEveryEarlierProposalWasAcceptedOrExpired(MatchProposalStatus status) {
		propose(recipient, status);
		propose(recipient, status);

		assertThatCode(() -> propose(recipient, MatchProposalStatus.PENDING)).doesNotThrowAnyException();
	}

	@Test
	void allowsProposingTheSameMatchToSeveralMembers() {
		propose(recipient, MatchProposalStatus.PENDING);
		var another = users.save(EntityFixtures.user(entityManager, "다른상대", Gender.FEMALE));

		assertThatCode(() -> propose(another, MatchProposalStatus.PENDING)).doesNotThrowAnyException();
	}

	private void propose(User to, MatchProposalStatus status) {
		var proposal = proposals.saveAndFlush(MatchProposal.create(match, to, null, REPLY_DUE_AT));
		jdbc.update("UPDATE match_proposal SET status = ? WHERE id = ?", status.name(), proposal.getId());
	}
}
