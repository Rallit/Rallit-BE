package com.rallit.domain.match;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.court.repository.CourtSlotRepository;
import com.rallit.domain.match.dto.request.MatchCancelRequest;
import com.rallit.domain.match.dto.request.MatchCreateRequest.Reservation;
import com.rallit.domain.match.dto.request.MatchProposalCreateRequest;
import com.rallit.domain.match.dto.request.MatchProposalCreateRequest.NewMatch;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchCancelReason;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.match.service.MatchCancellationService;
import com.rallit.domain.match.service.MatchProposalService;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.config.TimeConfig;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
class MatchProposalConcurrencyTest extends IntegrationTestSupport {

	private static final int ROUNDS = 5;

	@Autowired private MatchProposalService proposals;
	@Autowired private MatchCancellationService cancellation;
	@Autowired private UserRepository users;
	@Autowired private CourtRepository courts;
	@Autowired private CourtSlotRepository courtSlots;
	@Autowired private MatchRepository matches;
	@Autowired private EntityManager entityManager;
	@Autowired private JdbcTemplate jdbc;

	private Instant startsAt;
	private Court court;
	private User host;
	private User recipient;

	@BeforeEach
	void setUp() {
		startsAt = Instant.now().truncatedTo(ChronoUnit.HOURS).plus(3, ChronoUnit.DAYS);
		court = courts.save(EntityFixtures.court());
		host = users.save(EntityFixtures.user(entityManager, nickname(), Gender.MALE));
		recipient = users.save(EntityFixtures.user(entityManager, nickname(), Gender.FEMALE));
	}

	@AfterEach
	void tearDown() {
		String courtMatches = "(select m.id from match m join court_slot s on s.id = m.court_slot_id where s.court_id = ?)";
		jdbc.update("delete from notification where match_id in " + courtMatches, court.getId());
		jdbc.update("delete from match_proposal where match_id in " + courtMatches, court.getId());
		jdbc.update("delete from match where court_slot_id in (select id from court_slot where court_id = ?)", court.getId());
		jdbc.update("delete from court_slot where court_id = ?", court.getId());
		jdbc.update("delete from court where id = ?", court.getId());
		for (User user : List.of(host, recipient)) {
			jdbc.update("delete from users where id = ?", user.getId());
		}
	}

	@Test
	void savesOnlyOneProposalForTheSameMatchAndMember() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			long matchId = open(host);

			assertThat(race(() -> propose(host, recipient, matchId), () -> propose(host, recipient, matchId)))
					.containsExactlyInAnyOrder("DONE", "PROPOSAL_DUPLICATED");
			assertThat(proposalStatuses(matchId)).containsExactly("PENDING");
		}
	}

	@Test
	void renewsAnExpiredProposalOnlyOnce() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			long matchId = open(host);
			propose(host, recipient, matchId);
			jdbc.update("update match_proposal set reply_due_at = ? where match_id = ?",
					Timestamp.from(Instant.now().minusSeconds(1)), matchId);

			assertThat(race(() -> propose(host, recipient, matchId), () -> propose(host, recipient, matchId)))
					.containsExactlyInAnyOrder("DONE", "PROPOSAL_DUPLICATED");
			assertThat(proposalStatuses(matchId)).containsExactly("EXPIRED", "PENDING");
		}
	}

	@Test
	void opensOnlyOneMatchForTheSameNewInput() throws Exception {
		assertThat(race(this::proposeNewMatch, this::proposeNewMatch))
				.containsExactlyInAnyOrder("DONE", "MATCH_DUPLICATED");

		assertThat(jdbc.queryForObject("select count(*) from court_slot where court_id = ?", Long.class, court.getId()))
				.isEqualTo(1);
	}

	@Test
	void letsTwoMembersProposeToEachOtherAtTheSameTime() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			long mine = open(host);
			long theirs = open(recipient);

			assertThat(race(() -> propose(host, recipient, mine), () -> propose(recipient, host, theirs)))
					.containsExactly("DONE", "DONE");
		}
	}

	@Test
	void rejectsOnlyOnce() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			long proposalId = proposalId(open(host));

			assertThat(race(() -> attempt(() -> proposals.reject(recipient.getId(), proposalId)),
					() -> attempt(() -> proposals.reject(recipient.getId(), proposalId))))
					.containsExactlyInAnyOrder("DONE", "PROPOSAL_NOT_PENDING");
		}
	}

	@Test
	void neverLeavesAWaitingProposalOnACanceledMatch() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			long matchId = open(host);
			long proposalId = proposalId(matchId);
			proposals.reject(recipient.getId(), proposalId);

			assertThat(race(() -> attempt(() -> proposals.cancelRejection(recipient.getId(), proposalId)),
					() -> attempt(() -> cancellation.cancelByHost(host.getId(), matchId,
							new MatchCancelRequest(MatchCancelReason.WEATHER, null)))))
					.satisfies(results -> {
						assertThat(results.get(0)).isIn("DONE", "MATCH_NOT_RECRUITING");
						assertThat(results.get(1)).isEqualTo("DONE");
						assertThat(proposalStatuses(matchId))
								.containsExactly(results.get(0).equals("DONE") ? "EXPIRED" : "REJECTED");
					});
		}
	}

	@Test
	void leavesNoMatchWhenTheProposalForNewInputFails() {
		var newMatch = newMatch(1, 0);

		assertThat(attempt(() -> proposals.propose(host.getId(),
				new MatchProposalCreateRequest(recipient.getId(), null, newMatch, null)))).isEqualTo("GENDER_NOT_RECRUITED");

		assertThat(jdbc.queryForObject("select count(*) from court_slot where court_id = ?", Long.class, court.getId()))
				.isZero();
	}

	private List<String> race(Callable<String> first, Callable<String> second) throws Exception {
		var barrier = new CyclicBarrier(2);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var calls = new ArrayList<Callable<String>>();
			for (var call : List.of(first, second)) {
				calls.add(() -> {
					barrier.await();
					return call.call();
				});
			}
			var results = new ArrayList<String>();
			for (var result : executor.invokeAll(calls, 30, TimeUnit.SECONDS)) {
				results.add(result.get());
			}
			return results;
		}
	}

	private String propose(User sender, User to, long matchId) {
		return attempt(() -> proposals.propose(sender.getId(),
				new MatchProposalCreateRequest(to.getId(), matchId, null, null)));
	}

	private String proposeNewMatch() {
		return attempt(() -> proposals.propose(host.getId(),
				new MatchProposalCreateRequest(recipient.getId(), null, newMatch(0, 1), null)));
	}

	private NewMatch newMatch(int maleRecruitCount, int femaleRecruitCount) {
		var date = LocalDate.ofInstant(startsAt, TimeConfig.SERVICE_ZONE).toString();
		return new NewMatch(new Reservation(court.getId(), "3", date, "14:00", "16:00"), Set.of(MatchType.SINGLES),
				maleRecruitCount, femaleRecruitCount, 10000, false);
	}

	private long proposalId(long matchId) {
		return proposals.propose(host.getId(),
				new MatchProposalCreateRequest(recipient.getId(), matchId, null, null)).proposalId();
	}

	private static String attempt(Runnable action) {
		try {
			action.run();
			return "DONE";
		} catch (GeneralException failure) {
			return failure.getErrorReason().getCode();
		}
	}

	private List<String> proposalStatuses(long matchId) {
		return jdbc.queryForList("select status from match_proposal where match_id = ? order by id", String.class, matchId);
	}

	private long open(User opener) {
		var slot = courtSlots.save(EntityFixtures.courtSlot(court, opener, nickname(), startsAt));
		return matches.save(Match.builder().courtSlot(slot).host(opener).matchTypes(Set.of(MatchType.SINGLES))
				.maleRecruitCount(1).femaleRecruitCount(1).participationFee(10000)
				.recruitmentDeadline(startsAt.minus(1, ChronoUnit.HOURS)).build()).getId();
	}

	private static String nickname() {
		return "동시" + UUID.randomUUID().toString().substring(0, 8);
	}
}
