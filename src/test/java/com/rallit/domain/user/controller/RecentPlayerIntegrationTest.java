package com.rallit.domain.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.court.repository.CourtSlotRepository;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.repository.MatchApplicationRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.config.TimeConfig;
import com.rallit.support.EntityFixtures;
import com.rallit.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.hamcrest.Matcher;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
class RecentPlayerIntegrationTest extends IntegrationTestSupport {
  private static final String RECENT = "/api/v1/users/players/recent";
  private static final Duration MATCH_LENGTH = Duration.ofHours(2);

  @Autowired MockMvc mvc;
  @Autowired TokenSessionService sessions;
  @Autowired UserRepository users;
  @Autowired CourtRepository courts;
  @Autowired CourtSlotRepository slots;
  @Autowired MatchRepository matches;
  @Autowired MatchApplicationRepository applications;
  @Autowired EntityManager entityManager;
  @Autowired EntityManagerFactory entityManagerFactory;
  @Autowired JdbcTemplate jdbc;
  @MockitoBean Clock clock;

  private final List<Long> userIds = new ArrayList<>();
  private Instant now;
  private Court court;
  private int courtNumber;

  @BeforeEach
  void setUp() {
    now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    when(clock.instant()).thenReturn(now);
    court = courts.save(EntityFixtures.court());
  }

  @AfterEach
  void tearDown() {
    jdbc.update("""
        delete from match_application where match_id in (
          select m.id from match m join court_slot s on s.id = m.court_slot_id where s.court_id = ?)
        """, court.getId());
    jdbc.update(
        "delete from match where court_slot_id in (select id from court_slot where court_id = ?)",
        court.getId());
    jdbc.update("delete from court_slot where court_id = ?", court.getId());
    jdbc.update("delete from court where id = ?", court.getId());
    userIds.forEach(id -> jdbc.update("delete from users where id = ?", id));
  }

  @Test
  void listsHostsAndConfirmedPlayersFromHostedAndJoinedMatchesInRecentOrder() throws Exception {
    var viewer = user();
    var early = user();
    var late = user();
    var host = user();
    var again = user();
    played(3, viewer, early, again);
    played(1, host, late, viewer, again);

    recent(viewer)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON200"))
        .andExpect(jsonPath("$.result[*].userId").value(ids(host, late, again, early)));
    recent(host)
        .andExpect(jsonPath("$.result[*].userId").value(ids(viewer, late, again)));
  }

  @Test
  void showsCardFieldsAndWhetherEachPlayerAcceptsProposals() throws Exception {
    var viewer = user();
    var accepting = user();
    var declining = user();
    jdbc.update("update users set profile_image_key = 'profiles/sample.jpg' where id = ?",
        accepting.getId());
    jdbc.update("update users set proposal_enabled = false where id = ?", declining.getId());
    played(1, viewer, accepting, declining);

    recent(viewer)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.length()").value(2))
        .andExpect(jsonPath("$.result[0].userId").value(accepting.getId()))
        .andExpect(jsonPath("$.result[0].nickname").value(accepting.getNickname()))
        .andExpect(jsonPath("$.result[0].profileImageUrl")
            .value("/api/v1/users/" + accepting.getId() + "/profile-image"))
        .andExpect(jsonPath("$.result[0].experienceYears").isNumber())
        .andExpect(jsonPath("$.result[0].ntrp").value("3.0"))
        .andExpect(jsonPath("$.result[0].activityAreas[0].code").value("11440"))
        .andExpect(jsonPath("$.result[0].activityAreas[0].name").value("마포구"))
        .andExpect(jsonPath("$.result[0].preferredTimeSlots[0]").value("WEEKEND_MORNING"))
        .andExpect(jsonPath("$.result[0].proposalAvailable").value(true))
        .andExpect(jsonPath("$.result[0].email").doesNotExist())
        .andExpect(jsonPath("$.result[1].userId").value(declining.getId()))
        .andExpect(jsonPath("$.result[1]", hasKey("profileImageUrl")))
        .andExpect(jsonPath("$.result[1].profileImageUrl").value(nullValue()))
        .andExpect(jsonPath("$.result[1].proposalAvailable").value(false));
  }

  @Test
  void ignoresMatchesThatWereCanceledOrHaveNotEnded() throws Exception {
    var viewer = user();
    var canceled = played(1, viewer, user());
    jdbc.update("update match set status = 'CANCELED' where id = ?", canceled.getId());
    match(now.minus(Duration.ofHours(1)), viewer, user());
    match(now.plus(Duration.ofDays(1)), user(), viewer);
    played(1, user(), user());

    recent(viewer).andExpect(status().isOk()).andExpect(jsonPath("$.result").isEmpty());
  }

  @Test
  void countsAMatchFromTheMomentItEnds() throws Exception {
    var viewer = user();
    var justEnded = user();
    match(now.minus(MATCH_LENGTH), viewer, justEnded);
    match(now.minus(MATCH_LENGTH).plusMillis(1), viewer, user());

    recent(viewer).andExpect(jsonPath("$.result[*].userId").value(ids(justEnded)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PENDING", "PAYMENT_PENDING", "REJECTED", "CANCELED", "EXPIRED"})
  void ignoresApplicationsThatWereNotConfirmed(String applicationStatus) throws Exception {
    var viewer = user();
    var confirmed = user();
    var unconfirmed = user();
    var hosted = played(1, viewer, confirmed, unconfirmed);
    changeApplication(hosted, unconfirmed, applicationStatus);
    var joined = played(2, user(), user(), viewer);
    changeApplication(joined, viewer, applicationStatus);

    recent(viewer).andExpect(jsonPath("$.result[*].userId").value(ids(confirmed)));
  }

  @Test
  void picksThreeRecentMatchesWithParticipantsBeforeFilteringPlayers() throws Exception {
    var viewer = user();
    var withdrawn = user();
    var second = user();
    var third = user();
    var fourth = user();
    played(1, viewer);
    played(2, viewer, withdrawn);
    played(3, viewer, second);
    played(4, viewer, third);
    played(5, viewer, fourth);
    jdbc.update("update users set status = 'WITHDRAWN' where id = ?", withdrawn.getId());

    recent(viewer).andExpect(jsonPath("$.result[*].userId").value(ids(second, third)));
  }

  @Test
  void picksTheLatestThreeAcrossHostedAndJoinedMatches() throws Exception {
    var viewer = user();
    var first = user();
    var second = user();
    var third = user();
    played(4, viewer, user());
    played(4, user(), viewer);
    played(3, viewer, third);
    played(3, second, viewer);
    played(1, viewer, first);

    recent(viewer).andExpect(jsonPath("$.result[*].userId").value(ids(first, second, third)));
  }

  @Test
  void prefersTheLaterCreatedMatchWhenStartTimesAreTheSame() throws Exception {
    var viewer = user();
    var joinedHost = user();
    var fourth = user();
    var fifth = user();
    played(1, viewer, user());
    played(1, viewer, user());
    played(1, joinedHost, viewer);
    played(1, viewer, fourth);
    played(1, viewer, fifth);

    recent(viewer).andExpect(jsonPath("$.result[*].userId").value(ids(fifth, fourth, joinedHost)));
  }

  @Test
  void showsTheSeoulDateOfTheLatestPlayedMatchOnPublicProfiles() throws Exception {
    var viewer = user();
    var host = user();
    var player = user();
    var date = LocalDate.ofInstant(now, TimeConfig.SERVICE_ZONE).minusDays(8);
    match(date.minusDays(5).atTime(14, 0).atZone(TimeConfig.SERVICE_ZONE).toInstant(), host, player);
    match(date.atTime(6, 0).atZone(TimeConfig.SERVICE_ZONE).toInstant(), host, player);
    var canceled = played(3, host, player);
    jdbc.update("update match set status = 'CANCELED' where id = ?", canceled.getId());
    played(2, host);
    match(now.plus(Duration.ofDays(1)), host, player);
    changeApplication(played(1, user(), player), player, "REJECTED");

    for (User member : List.of(host, player)) {
      profile(viewer, member)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.result.userId").value(member.getId()))
          .andExpect(jsonPath("$.result.recentMatchDate").value(date.toString()));
    }
    profile(viewer, viewer)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result", hasKey("recentMatchDate")))
        .andExpect(jsonPath("$.result.recentMatchDate").value(nullValue()));
  }

  @Test
  void showsTheStartDateWhenTheLatestMatchEndsAfterMidnight() throws Exception {
    var host = user();
    var date = LocalDate.ofInstant(now, TimeConfig.SERVICE_ZONE).minusDays(3);
    match(date.atTime(23, 0).atZone(TimeConfig.SERVICE_ZONE).toInstant(), host, user());

    profile(host, host)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.recentMatchDate").value(date.toString()));
  }

  @Test
  void usesTheSameNumberOfQueriesRegardlessOfPlayerCount() throws Exception {
    var pair = user();
    var group = user();
    acceptProposals(played(1, pair, user()));
    acceptProposals(played(1, group, user(), user()));
    acceptProposals(played(2, user(), group, user(), user()));
    acceptProposals(played(3, user(), group, user()));

    long forOnePlayer = queriesFor(pair, 1);
    long forManyPlayers = queriesFor(group, 7);

    assertThat(forManyPlayers).isEqualTo(forOnePlayer);
  }

  @Test
  void allowsListingOnlyAfterOnboarding() throws Exception {
    var pending = users.save(User.signUp());
    userIds.add(pending.getId());

    recent(pending)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMMON403"))
        .andExpect(jsonPath("$.message").value("온보딩을 완료한 회원만 이용할 수 있습니다."));
    mvc.perform(get(RECENT)).andExpect(status().isUnauthorized());
    recent(user()).andExpect(status().isOk()).andExpect(jsonPath("$.result").isEmpty());
  }

  private long queriesFor(User viewer, int expectedPlayers) throws Exception {
    String bearer = bearer(viewer);
    var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    statistics.setStatisticsEnabled(true);
    try {
      statistics.clear();
      mvc.perform(get(RECENT).header("Authorization", bearer))
          .andExpect(jsonPath("$.result.length()").value(expectedPlayers))
          .andExpect(jsonPath("$.result[0].proposalAvailable").value(true));
      return statistics.getPrepareStatementCount();
    } finally {
      statistics.setStatisticsEnabled(false);
    }
  }

  private void acceptProposals(Match match) {
    jdbc.update("""
        update users set proposal_enabled = true
        where id = ? or id in (select applicant_user_id from match_application where match_id = ?)
        """, match.getHost().getId(), match.getId());
  }

  private ResultActions recent(User viewer) throws Exception {
    return mvc.perform(get(RECENT).header("Authorization", bearer(viewer)));
  }

  private ResultActions profile(User viewer, User target) throws Exception {
    return mvc.perform(get("/api/v1/users/" + target.getId() + "/profile")
        .header("Authorization", bearer(viewer)));
  }

  private String bearer(User user) {
    return "Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken();
  }

  private Match played(int daysAgo, User host, User... confirmed) {
    return match(now.minus(Duration.ofDays(daysAgo)).minus(MATCH_LENGTH), host, confirmed);
  }

  private Match match(Instant startsAt, User host, User... confirmed) {
    CourtSlot slot = slots.save(
        EntityFixtures.courtSlot(court, host, String.valueOf(++courtNumber), startsAt));
    Match match = matches.save(EntityFixtures.match(slot, host));
    for (User applicant : confirmed) {
      MatchApplication application = EntityFixtures.matchApplication(match, applicant);
      EntityFixtures.confirm(application, startsAt.minus(Duration.ofDays(1)));
      applications.save(application);
    }
    return match;
  }

  private void changeApplication(Match match, User applicant, String applicationStatus) {
    assertThat(jdbc.update("""
        update match_application
        set status = ?, closed_at = case when ? in ('REJECTED', 'CANCELED', 'EXPIRED') then now() end
        where match_id = ? and applicant_user_id = ?
        """, applicationStatus, applicationStatus, match.getId(), applicant.getId())).isOne();
  }

  private User user() {
    String nickname = "최근" + UUID.randomUUID().toString().substring(0, 8);
    User user = users.save(EntityFixtures.user(entityManager, nickname, Gender.FEMALE));
    userIds.add(user.getId());
    return user;
  }

  private static Matcher<Iterable<? extends Integer>> ids(User... expected) {
    return contains(Stream.of(expected).map(user -> user.getId().intValue()).toArray(Integer[]::new));
  }
}
