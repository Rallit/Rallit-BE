package com.rallit.domain.ranking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.entity.MatchResult;
import com.rallit.domain.match.enums.MatchOutcome;
import com.rallit.domain.ranking.dto.RankingPlayerResponse;
import com.rallit.domain.ranking.enums.RankingPeriod;
import com.rallit.domain.ranking.enums.RankingSort;
import com.rallit.domain.ranking.repository.RankingRepository;
import com.rallit.domain.ranking.service.RankingService;
import com.rallit.domain.user.entity.User;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
class RankingConsistencyTest extends IntegrationTestSupport {

	private static final Instant TODAY = Instant.parse("2027-01-26T15:00:00Z");
	private static final Instant YESTERDAY = Instant.parse("2027-01-26T05:00:00Z");

	@Autowired private RankingService service;
	@Autowired private EntityManager entityManager;
	@Autowired private TransactionTemplate transaction;
	@Autowired private JdbcTemplate jdbc;
	@MockitoSpyBean private RankingRepository rankings;
	@MockitoBean private Clock clock;

	private Court court;
	private User winner;
	private User loser;
	private Long resultId;

	@BeforeEach
	void setUp() {
		when(clock.instant()).thenReturn(TODAY.plusSeconds(3600));
		transaction.executeWithoutResult(status -> {
			court = EntityFixtures.court();
			entityManager.persist(court);
			winner = RankingFixtures.member(entityManager);
			loser = RankingFixtures.member(entityManager);
			resultId = result(Map.of(winner, MatchOutcome.WIN)).getId();
			result(Map.of(loser, MatchOutcome.LOSS));
		});
	}

	@AfterEach
	void tearDown() {
		String matches = "select m.id from match m join court_slot s on s.id = m.court_slot_id where s.court_id = ?";
		jdbc.update("delete from match_result_player where match_result_id in (select id from match_result where match_id in ("
				+ matches + "))", court.getId());
		jdbc.update("delete from match_result where match_id in (" + matches + ")", court.getId());
		jdbc.update("delete from match where id in (" + matches + ")", court.getId());
		jdbc.update("delete from court_slot where court_id = ?", court.getId());
		jdbc.update("delete from court where id = ?", court.getId());
		jdbc.update("delete from users where id in (?, ?)", winner.getId(), loser.getId());
	}

	@Test
	void readsOneMomentEvenWhenAResultIsVoidedInBetween() {
		var query = mockingDetails(rankings).getMockCreationSettings().getDefaultAnswer();
		doAnswer(call -> {
			voidWinnerResult();
			return query.answer(call);
		}).when(rankings).sumScores(any(), eq(TODAY));

		assertThat(list()).extracting(RankingPlayerResponse::userId, RankingPlayerResponse::rankChange)
				.containsExactly(tuple(winner.getId(), 0), tuple(loser.getId(), 0));
		assertThat(list()).extracting(RankingPlayerResponse::userId).containsExactly(loser.getId());
	}

	private void voidWinnerResult() {
		var separate = new TransactionTemplate(transaction.getTransactionManager());
		separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		separate.executeWithoutResult(status -> entityManager.find(MatchResult.class, resultId).voidByReports());
	}

	private List<RankingPlayerResponse> list() {
		return service.list(loser.getId(), RankingPeriod.WEEK, RankingSort.POINTS, 0, 20).players().items();
	}

	private MatchResult result(Map<User, MatchOutcome> outcomes) {
		return RankingFixtures.result(entityManager,
				RankingFixtures.match(entityManager, court, winner, YESTERDAY, true), outcomes);
	}
}
