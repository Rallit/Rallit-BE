package com.rallit.domain.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rallit.domain.auth.dto.internal.SocialIdentity;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.model.OAuthProvider;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.user.service.UserRegistrationService;
import com.rallit.support.IntegrationTestSupport;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
class FavoritePlayerIntegrationTest extends IntegrationTestSupport {
  private static final String FAVORITES = "/api/v1/users/me/favorite-players";
  private static final String FAVORITE = FAVORITES + "/{userId}";
  private static final String PROFILE = "/api/v1/users/{userId}/profile";

  @Autowired MockMvc mvc;
  @Autowired UserRegistrationService users;
  @Autowired TokenSessionService sessions;
  @Autowired JdbcTemplate jdbc;
  @Autowired PlatformTransactionManager transactions;

  private Member me;
  private Member player;

  @BeforeEach
  void setUp() throws Exception {
    me = onboardedMember();
    player = onboardedMember();
  }

  @Test
  void turnsTheHeartOnAndOff() throws Exception {
    requireHeart(me, player, false);

    send(me, put(FAVORITE, player.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON200"))
        .andExpect(jsonPath("$.result").doesNotExist());
    requireHeart(me, player, true);

    send(me, delete(FAVORITE, player.id()))
        .andExpect(status().isNoContent())
        .andExpect(content().string(""));
    requireHeart(me, player, false);
  }

  @Test
  void showsTheHeartOnlyToTheMemberWhoRegistered() throws Exception {
    var other = onboardedMember();
    register(me, player);

    requireHeart(other, player, false);
    requireHeart(player, me, false);
    requireHeart(player, player, false);
  }

  @Test
  void keepsOneRowWhenTheSamePlayerIsRegisteredAgain() throws Exception {
    register(me, player);

    register(me, player);

    assertThat(countRows(me, player)).isEqualTo(1);
  }

  @Test
  void registersAgainAfterRemoval() throws Exception {
    register(me, player);
    send(me, delete(FAVORITE, player.id())).andExpect(status().isNoContent());

    register(me, player);

    requireHeart(me, player, true);
  }

  @Test
  void removesOnlyMyRegistrationOfThatPlayer() throws Exception {
    var another = onboardedMember();
    register(me, player);
    register(me, another);
    register(another, player);

    send(me, delete(FAVORITE, player.id())).andExpect(status().isNoContent());

    requireHeart(me, player, false);
    requireHeart(me, another, true);
    requireHeart(another, player, true);
  }

  @Test
  void acceptsRemovingAPlayerWhoIsNotRegistered() throws Exception {
    send(me, delete(FAVORITE, player.id())).andExpect(status().isNoContent());
  }

  @Test
  void acceptsRemovingAMemberWhoDoesNotExist() throws Exception {
    send(me, delete(FAVORITE, Long.MAX_VALUE)).andExpect(status().isNoContent());
  }

  @Test
  void registersAPlayerWhoDoesNotReceiveProposals() throws Exception {
    send(me, get(PROFILE, player.id())).andExpect(jsonPath("$.result.proposalAvailable").value(false));

    register(me, player);

    requireHeart(me, player, true);
  }

  @Test
  void rejectsMyself() throws Exception {
    send(me, put(FAVORITE, me.id()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON400"))
        .andExpect(jsonPath("$.message").value("본인은 관심 플레이어로 등록할 수 없습니다."));
  }

  @Test
  void rejectsAMemberWhoDoesNotExist() throws Exception {
    requireNotFound(Long.MAX_VALUE);
  }

  @Test
  void rejectsAMemberWhoHasNotFinishedOnboarding() throws Exception {
    requireNotFound(login().id());
  }

  @Test
  void rejectsAPlayerWhoWithdrewEvenWhenAlreadyRegistered() throws Exception {
    register(me, player);
    withdraw(player);

    requireNotFound(player.id());
  }

  @Test
  void removesAPlayerWhoWithdrew() throws Exception {
    register(me, player);
    withdraw(player);

    send(me, delete(FAVORITE, player.id())).andExpect(status().isNoContent());

    assertThat(countRows(me, player)).isZero();
  }

  @ParameterizedTest
  @ValueSource(strings = {"PUT", "DELETE"})
  void rejectsAnIdThatIsNotANumber(String method) throws Exception {
    send(me, request(HttpMethod.valueOf(method), FAVORITE, "abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON400"));
  }

  @ParameterizedTest
  @CsvSource({"GET, " + FAVORITES, "PUT, " + FAVORITE, "DELETE, " + FAVORITE})
  void requiresOnboarding(String method, String path) throws Exception {
    var pending = login();
    insert(pending, player);

    send(pending, request(HttpMethod.valueOf(method), path, player.id()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMMON403"));

    assertThat(countRows(pending, player)).isEqualTo(1);
  }

  @ParameterizedTest
  @CsvSource({"GET, " + FAVORITES, "PUT, " + FAVORITE, "DELETE, " + FAVORITE})
  void requiresLogin(String method, String path) throws Exception {
    mvc.perform(request(HttpMethod.valueOf(method), path, player.id()))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH401"));
  }

  @Test
  void acceptsARegistrationWhileTheSameOneIsBeingSaved() throws Exception {
    assertThat(statusAfterUnfinished(() -> insert(me, player))).isEqualTo(200);

    assertThat(countRows(me, player)).isEqualTo(1);
  }

  @Test
  void registersAgainWhileTheRemovalIsBeingSaved() throws Exception {
    register(me, player);

    assertThat(statusAfterUnfinished(() -> jdbc.update(
        "delete from favorite_player where user_id = ? and player_user_id = ?", me.id(), player.id())))
        .isEqualTo(200);

    assertThat(countRows(me, player)).isEqualTo(1);
  }

  @Test
  void doesNotWaitWhileThePlayerRegistersMe() throws Exception {
    try (var pool = Executors.newSingleThreadExecutor()) {
      var response = new TransactionTemplate(transactions).execute(status -> {
        insert(player, me);
        var pending = pool.submit(() -> send(me, put(FAVORITE, player.id())));
        return assertDoesNotThrow(() -> pending.get(5, TimeUnit.SECONDS));
      });
      response.andExpect(status().isOk());
    }

    assertThat(countRows(me, player)).isEqualTo(1);
    assertThat(countRows(player, me)).isEqualTo(1);
  }

  @Test
  void databaseRejectsTheSamePlayerTwice() {
    insert(me, player);

    assertThatThrownBy(() -> insert(me, player))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("uk_favorite_player_user_id_player_user_id");
  }

  @Test
  void databaseRejectsMyself() {
    assertThatThrownBy(() -> insert(me, me))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("ck_favorite_player_not_self");
  }

  private void requireNotFound(long id) throws Exception {
    send(me, put(FAVORITE, id))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
  }

  private int statusAfterUnfinished(Runnable earlier) throws Exception {
    try (var pool = Executors.newSingleThreadExecutor()) {
      var pending = new TransactionTemplate(transactions).execute(status -> {
        earlier.run();
        var response = pool.submit(() -> send(me, put(FAVORITE, player.id())));
        await().alias("request waits for the earlier one").pollInSameThread().atMost(10, TimeUnit.SECONDS)
            .until(() -> Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists (
                    select 1 from pg_stat_activity where pg_backend_pid() = any(pg_blocking_pids(pid))
                )
                """, Boolean.class)));
        return response;
      });
      return pending.get(15, TimeUnit.SECONDS).andReturn().getResponse().getStatus();
    }
  }

  private void insert(Member member, Member favorite) {
    jdbc.update("""
        insert into favorite_player (user_id, player_user_id, created_at, updated_at)
        values (?, ?, now(), now())
        """, member.id(), favorite.id());
  }

  private int countRows(Member member, Member favorite) {
    return jdbc.queryForObject(
        "select count(*) from favorite_player where user_id = ? and player_user_id = ?",
        Integer.class, member.id(), favorite.id());
  }

  private void withdraw(Member member) {
    jdbc.update("update users set status = 'WITHDRAWN' where id = ?", member.id());
  }

  private void register(Member member, Member favorite) throws Exception {
    send(member, put(FAVORITE, favorite.id())).andExpect(status().isOk());
  }

  private void requireHeart(Member viewer, Member target, boolean favorite) throws Exception {
    send(viewer, get(PROFILE, target.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.favorite").value(favorite));
  }

  private ResultActions send(Member member, MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request.header("Authorization", member.bearer()));
  }

  private Member onboardedMember() throws Exception {
    var member = login();
    send(member, post("/api/v1/users/me/onboarding").contentType("application/json").content("""
        {
          "nickname": "%s",
          "gender": "FEMALE",
          "ageGroup": "TWENTIES",
          "tennisStartedOn": "2024-11",
          "ntrp": "3.0"
        }
        """.formatted(member.nickname())))
        .andExpect(status().isOk());
    return member;
  }

  private Member login() {
    String subject = UUID.randomUUID().toString();
    var user = users.getOrCreateUser(
        new SocialIdentity(OAuthProvider.KAKAO, subject, subject + "@example.test", true, null));
    return new Member(user.getId(), user.getNickname(),
        "Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken());
  }

  private record Member(long id, String nickname, String bearer) {}
}
