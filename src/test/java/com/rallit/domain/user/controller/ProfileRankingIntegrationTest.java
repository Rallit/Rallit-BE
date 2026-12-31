package com.rallit.domain.user.controller;

import static com.rallit.domain.match.enums.MatchGameOutcome.FORFEIT;
import static com.rallit.domain.match.enums.MatchGameOutcome.LOSS;
import static com.rallit.domain.match.enums.MatchGameOutcome.WIN;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.match.dto.request.MatchGameRequest;
import com.rallit.domain.match.dto.request.MatchResultReportRequest;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchResult;
import com.rallit.domain.match.enums.MatchGameOutcome;
import com.rallit.domain.match.enums.MatchOutcome;
import com.rallit.domain.match.enums.MatchResultReportReason;
import com.rallit.domain.match.service.MatchResultConfirmationJob;
import com.rallit.domain.match.service.MatchResultService;
import com.rallit.domain.ranking.RankingFixtures;
import com.rallit.domain.user.entity.User;
import com.rallit.global.config.TimeConfig;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
@Transactional
class ProfileRankingIntegrationTest extends IntegrationTestSupport {
  private static final Duration MICROSECOND = Duration.ofNanos(1000);
  private static final Instant NOW = seoul("2027-01-27T15:00");
  private static final Instant YESTERDAY = seoul("2027-01-26T20:00");
  private static final Instant LAST_MONTH = seoul("2026-12-20T20:00");

  @Autowired private MockMvc mvc;
  @Autowired private TokenSessionService sessions;
  @Autowired private MatchResultService results;
  @Autowired private MatchResultConfirmationJob job;
  @Autowired private EntityManager entityManager;
  @MockitoBean private Clock clock;

  private Court court;
  private User me;
  private User rival;
  private User third;
  private User fourth;

  @BeforeEach
  void setUp() {
    when(clock.instant()).thenReturn(NOW);
    court = EntityFixtures.court();
    entityManager.persist(court);
    me = RankingFixtures.member(entityManager);
    rival = RankingFixtures.member(entityManager);
    third = RankingFixtures.member(entityManager);
    fourth = RankingFixtures.member(entityManager);
  }

  @Test
  void showsTheRankOfLastMonthNextToTheNickname() throws Exception {
    ranked(LAST_MONTH, Map.of(
        rival, MatchOutcome.WIN, third, MatchOutcome.WIN, fourth, MatchOutcome.NO_SHOW));
    ranked(YESTERDAY, Map.of(me, MatchOutcome.WIN, rival, MatchOutcome.LOSS));

    badge(rival, "2026-12", 1);
    badge(third, "2026-12", 1);
    badge(fourth, "2026-12", 3);
    noBadge(me);
    request("/api/v1/rankings/previous?period=MONTH", fourth)
        .andExpect(jsonPath("$.result.me.rank").value(3));
  }

  @Test
  void showsTheBadgeOfAnyRankOnMyOwnProfileToo() throws Exception {
    Map<User, MatchOutcome> outcomes = new HashMap<>(Map.of(me, MatchOutcome.LOSS));
    for (int count = 0; count < 45; count++) {
      outcomes.put(RankingFixtures.member(entityManager), MatchOutcome.WIN);
    }
    ranked(LAST_MONTH, outcomes);

    profile(me, me)
        .andExpect(jsonPath("$.result.rankBadge.month").value("2026-12"))
        .andExpect(jsonPath("$.result.rankBadge.rank").value(46));
  }

  @ParameterizedTest
  @CsvSource({"2027-01-01T00:00, 2026-12", "2027-02-01T00:00, 2027-01"})
  void changesTheBadgeAtMidnightOnTheFirstInSeoul(String midnight, String lastMonth) throws Exception {
    Instant firstDay = seoul(midnight);
    ranked(firstDay.minus(MICROSECOND), Map.of(rival, MatchOutcome.LOSS));
    ranked(firstDay, Map.of(third, MatchOutcome.WIN));

    at(firstDay.minus(MICROSECOND));
    noBadge(rival);

    at(firstDay);
    badge(rival, lastMonth, 1);
    noBadge(third);
  }

  @Test
  void leavesOutResultsBeforeLastMonth() throws Exception {
    Instant firstDay = seoul("2026-12-01T00:00");
    ranked(firstDay.minus(MICROSECOND), Map.of(third, MatchOutcome.WIN));
    ranked(firstDay, Map.of(rival, MatchOutcome.LOSS));

    badge(rival, "2026-12", 1);
    noBadge(third);
  }

  @Test
  void updatesTheBadgeWhenAResultOfLastMonthIsVoided() throws Exception {
    MatchResult voided = ranked(LAST_MONTH, Map.of(rival, MatchOutcome.WIN));
    ranked(LAST_MONTH, Map.of(third, MatchOutcome.LOSS));
    badge(third, "2026-12", 2);

    entityManager.find(MatchResult.class, voided.getId()).voidByReports();

    badge(third, "2026-12", 1);
    noBadge(rival);
  }

  @Test
  void countsEachMatchOnceFromMySide() throws Exception {
    played(YESTERDAY, game(Map.of(me, WIN, rival, LOSS)), game(Map.of(me, WIN, rival, LOSS)));
    played(YESTERDAY, game(Map.of(me, WIN, rival, LOSS)), game(Map.of(me, LOSS, rival, WIN)));
    played(YESTERDAY, game(Map.of(me, LOSS, rival, WIN)));
    played(YESTERDAY, game(Map.of(me, LOSS, rival, WIN)), game(Map.of(me, LOSS, rival, WIN)),
        game(Map.of(me, WIN, rival, LOSS)));

    headToHead(me, rival, 1, 1, 2);
    headToHead(rival, me, 2, 1, 1);
  }

  @Test
  void showsNoRecordOfOtherMembersOrOnMyOwnProfile() throws Exception {
    played(YESTERDAY, game(Map.of(me, WIN, rival, LOSS)));

    noHeadToHead(third, rival);
    noHeadToHead(me, me);
  }

  @Test
  void showsARecordOfOnlyDraws() throws Exception {
    played(YESTERDAY, game(Map.of(me, WIN, rival, LOSS)), game(Map.of(me, LOSS, rival, WIN)));

    headToHead(me, rival, 0, 1, 0);
  }

  @Test
  void countsOnlyTheGamesPlayedOnOppositeTeams() throws Exception {
    played(YESTERDAY,
        game(Map.of(me, LOSS, third, LOSS, rival, WIN, fourth, WIN)),
        game(Map.of(me, WIN, rival, WIN, third, LOSS, fourth, LOSS)),
        game(Map.of(me, WIN, rival, WIN, third, LOSS, fourth, LOSS)));

    headToHead(me, rival, 0, 0, 1);
    headToHead(me, fourth, 1, 0, 0);
  }

  @Test
  void leavesOutMatchesWithoutAGameAgainstEachOther() throws Exception {
    played(YESTERDAY, game(Map.of(me, WIN, rival, WIN, third, LOSS, fourth, LOSS)),
        game(Map.of(me, LOSS, rival, FORFEIT, third, WIN, fourth, WIN)));
    played(YESTERDAY, game(Map.of(me, WIN, third, LOSS)), game(Map.of(rival, WIN, fourth, LOSS)));

    noHeadToHead(me, rival);
  }

  @Test
  void countsForfeitsAsLosses() throws Exception {
    played(YESTERDAY, game(Map.of(me, WIN, rival, FORFEIT)));
    played(YESTERDAY, game(Map.of(me, LOSS, third, FORFEIT, rival, WIN, fourth, WIN)));

    headToHead(me, rival, 1, 0, 1);
    headToHead(rival, me, 1, 0, 1);
    noHeadToHead(me, third);
  }

  @Test
  void countsAGameBetweenOneAndTwoPlayers() throws Exception {
    played(YESTERDAY, game(Map.of(me, WIN, rival, FORFEIT, third, LOSS)));

    headToHead(me, rival, 1, 0, 0);
    headToHead(third, me, 0, 0, 1);
    noHeadToHead(rival, third);
    noHeadToHead(me, fourth);
  }

  @Test
  void includesUnrankedMatchesOfEveryMonth() throws Exception {
    for (Instant confirmedAt : List.of(seoul("2026-10-05T20:00"), LAST_MONTH, YESTERDAY)) {
      record(RankingFixtures.unrankedMatch(entityManager, court, me, confirmedAt), confirmedAt,
          game(Map.of(me, WIN, rival, LOSS)));
    }

    headToHead(me, rival, 3, 0, 0);
    noBadge(rival);
    request("/api/v1/rankings/" + rival.getId(), me)
        .andExpect(jsonPath("$.result.rank").value(nullValue()));
  }

  @Test
  void leavesOutAMatchVoidedByReports() throws Exception {
    long matchId = played(YESTERDAY, game(Map.of(me, WIN, rival, LOSS)));
    headToHead(me, rival, 1, 0, 0);

    for (User reporter : List.of(me, rival, third)) {
      results.report(reporter.getId(), matchId,
          new MatchResultReportRequest(MatchResultReportReason.RESULT_MISMATCH, null));
    }

    noHeadToHead(me, rival);
  }

  @Test
  void leavesOutAMatchBeforeItsResultIsConfirmed() throws Exception {
    played(NOW.plus(MICROSECOND), game(Map.of(me, WIN, rival, LOSS)));

    noHeadToHead(me, rival);
  }

  private MatchResult ranked(Instant confirmedAt, Map<User, MatchOutcome> outcomes) {
    return RankingFixtures.result(entityManager,
        RankingFixtures.rankedMatch(entityManager, court, me, confirmedAt), outcomes);
  }

  @SafeVarargs
  private long played(Instant confirmedAt, Map<MatchGameOutcome, Set<Long>>... games) {
    return record(RankingFixtures.rankedMatch(entityManager, court, me, confirmedAt), confirmedAt, games);
  }

  @SafeVarargs
  private long record(Match match, Instant confirmedAt, Map<MatchGameOutcome, Set<Long>>... games) {
    Instant endsAt = confirmedAt.minus(Match.RESULT_CONFIRM_PERIOD);
    for (User applicant : List.of(rival, third, fourth)) {
      var application = MatchApplication.create(match, applicant, endsAt.minus(Duration.ofDays(2)),
          endsAt.minus(Duration.ofHours(3)));
      EntityFixtures.confirm(application, endsAt.minus(Duration.ofDays(1)));
      entityManager.persist(application);
    }
    at(endsAt);
    for (var game : games) {
      results.addGame(me.getId(), match.getId(), new MatchGameRequest(
          game.getOrDefault(WIN, Set.of()), game.getOrDefault(LOSS, Set.of()),
          game.getOrDefault(FORFEIT, Set.of()), null, null));
    }
    at(NOW);
    job.run();
    return match.getId();
  }

  private static Map<MatchGameOutcome, Set<Long>> game(Map<User, MatchGameOutcome> players) {
    return players.entrySet().stream().collect(Collectors.groupingBy(Map.Entry::getValue,
        Collectors.mapping(player -> player.getKey().getId(), Collectors.toSet())));
  }

  private void badge(User member, String month, int rank) throws Exception {
    profile(me, member)
        .andExpect(jsonPath("$.result.rankBadge.month").value(month))
        .andExpect(jsonPath("$.result.rankBadge.rank").value(rank));
  }

  private void noBadge(User member) throws Exception {
    profile(me, member)
        .andExpect(jsonPath("$.result", hasKey("rankBadge")))
        .andExpect(jsonPath("$.result.rankBadge").value(nullValue()));
  }

  private void headToHead(User viewer, User member, int myWins, int draws, int myLosses) throws Exception {
    profile(viewer, member)
        .andExpect(jsonPath("$.result.headToHead.myWins").value(myWins))
        .andExpect(jsonPath("$.result.headToHead.draws").value(draws))
        .andExpect(jsonPath("$.result.headToHead.myLosses").value(myLosses));
  }

  private void noHeadToHead(User viewer, User member) throws Exception {
    profile(viewer, member)
        .andExpect(jsonPath("$.result", hasKey("headToHead")))
        .andExpect(jsonPath("$.result.headToHead").value(nullValue()));
  }

  private ResultActions profile(User viewer, User member) throws Exception {
    return request("/api/v1/users/" + member.getId() + "/profile", viewer).andExpect(status().isOk());
  }

  private ResultActions request(String path, User user) throws Exception {
    entityManager.flush();
    entityManager.clear();
    return mvc.perform(get(path).header("Authorization",
        "Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken()));
  }

  private void at(Instant now) {
    when(clock.instant()).thenReturn(now);
    entityManager.flush();
    entityManager.clear();
  }

  private static Instant seoul(String dateTime) {
    return LocalDateTime.parse(dateTime).atZone(TimeConfig.SERVICE_ZONE).toInstant();
  }
}
