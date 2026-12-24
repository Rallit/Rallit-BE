package com.rallit.domain.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.rallit.domain.auth.dto.internal.SocialIdentity;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.model.OAuthProvider;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.user.service.UserRegistrationService;
import com.rallit.support.IntegrationTestSupport;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
class HomeFilterIntegrationTest extends IntegrationTestSupport {
  private static final String ME = "/api/v1/users/me";
  private static final String FAVORITES = ME + "/favorite-areas";
  private static final String FAVORITE = FAVORITES + "/{areaCode}";
  private static final String TIMES = ME + "/saved-times";
  private static final String TIME = TIMES + "/{savedTimeId}";
  private static final String CONDITIONS = ME + "/recent-conditions";
  private static final String CONDITIONS_PAYLOAD = """
      {"matchTypes": ["DOUBLES", "SINGLES"], "sameGenderOnly": true, "minNtrp": 2.5, "maxNtrp": 3.5}
      """;

  @Autowired MockMvc mvc;
  @Autowired UserRegistrationService users;
  @Autowired TokenSessionService sessions;
  @Autowired JdbcTemplate jdbc;
  @Autowired PlatformTransactionManager transactions;

  @Test
  void addsFavoriteAreasAndListsThemInCodeOrder() throws Exception {
    var member = onboardedMember();
    send(member, get(FAVORITES))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON200"))
        .andExpect(jsonPath("$.result").isEmpty());

    send(member, put(FAVORITE, "11680"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON200"))
        .andExpect(jsonPath("$.result.code").value("11680"))
        .andExpect(jsonPath("$.result.name").value("강남구"));
    send(member, put(FAVORITE, "11440")).andExpect(status().isOk());
    send(member, put(FAVORITE, "11410")).andExpect(status().isOk());
    send(member, put(FAVORITE, "11110")).andExpect(status().isOk());

    send(member, get(FAVORITES))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result[*].code", contains("11110", "11410", "11440", "11680")))
        .andExpect(jsonPath("$.result[*].name", contains("종로구", "서대문구", "마포구", "강남구")));
  }

  @Test
  void keepsOneFavoriteWhenTheSameAreaIsAddedAgain() throws Exception {
    var member = onboardedMember();
    send(member, put(FAVORITE, "11440")).andExpect(status().isOk());

    send(member, put(FAVORITE, "11440"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.code").value("11440"));

    send(member, get(FAVORITES)).andExpect(jsonPath("$.result[*].code", contains("11440")));
  }

  @Test
  void removesOnlyTheRequestedFavoriteAndAcceptsMissingOnes() throws Exception {
    var member = onboardedMember();
    var other = onboardedMember();
    send(member, put(FAVORITE, "11440")).andExpect(status().isOk());
    send(member, put(FAVORITE, "11680")).andExpect(status().isOk());
    send(other, put(FAVORITE, "11440")).andExpect(status().isOk());

    send(member, delete(FAVORITE, "11440"))
        .andExpect(status().isNoContent())
        .andExpect(content().string(""));
    send(member, delete(FAVORITE, "11440")).andExpect(status().isNoContent());
    send(member, delete(FAVORITE, "99999")).andExpect(status().isNoContent());

    send(member, get(FAVORITES)).andExpect(jsonPath("$.result[*].code", contains("11680")));
    send(other, get(FAVORITES)).andExpect(jsonPath("$.result[*].code", contains("11440")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"99999", "1144", "mapo"})
  void rejectsUnknownFavoriteAreas(String areaCode) throws Exception {
    var member = onboardedMember();

    send(member, put(FAVORITE, areaCode))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON400"))
        .andExpect(jsonPath("$.message").value("즐겨찾기할 지역을 확인해 주세요."));

    send(member, get(FAVORITES)).andExpect(jsonPath("$.result").isEmpty());
  }

  @Test
  void keepsFavoritesAndActivityAreasSeparate() throws Exception {
    var member = onboardedMember();
    send(member, put(ME + "/preferences").contentType("application/json")
        .content("{\"activityAreaCodes\": [\"11410\"]}")).andExpect(status().isOk());

    send(member, get(FAVORITES)).andExpect(jsonPath("$.result").isEmpty());
    send(member, put(FAVORITE, "11440")).andExpect(status().isOk());
    send(member, get(ME))
        .andExpect(jsonPath("$.result.profile.activityAreaCodes", contains("11410")));

    send(member, put(ME + "/preferences").contentType("application/json").content("{}"))
        .andExpect(status().isOk());
    send(member, get(FAVORITES)).andExpect(jsonPath("$.result[*].code", contains("11440")));
  }

  @Test
  void savesTimesAndListsThemInSavedOrder() throws Exception {
    var member = onboardedMember();
    send(member, get(TIMES))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON200"))
        .andExpect(jsonPath("$.result").isEmpty());

    save(member, "21:00", "24:00")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.code").value("COMMON201"))
        .andExpect(jsonPath("$.result.id").isNumber())
        .andExpect(jsonPath("$.result.startTime").value("21:00"))
        .andExpect(jsonPath("$.result.endTime").value("24:00"));
    save(member, "00:00", "01:00").andExpect(status().isCreated());
    save(member, "16:00", "19:00").andExpect(status().isCreated());

    send(member, get(TIMES))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result[*].startTime", contains("21:00", "00:00", "16:00")))
        .andExpect(jsonPath("$.result[*].endTime", contains("24:00", "01:00", "19:00")));
  }

  @Test
  void savesUpToFourTimesAndReportsDuplicatesBeforeTheLimit() throws Exception {
    var member = onboardedMember();
    save(member, "06:00", "08:00").andExpect(status().isCreated());
    save(member, "06:00", "08:00")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SAVED_TIME_DUPLICATED"));
    save(member, "06:00", "09:00").andExpect(status().isCreated());
    save(member, "07:00", "08:00").andExpect(status().isCreated());
    save(member, "19:00", "22:00").andExpect(status().isCreated());

    save(member, "20:00", "22:00")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SAVED_TIME_LIMIT_REACHED"))
        .andExpect(jsonPath("$.message").value("자주 쓰는 시간은 최대 4개까지 저장할 수 있습니다."));
    save(member, "19:00", "22:00")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("SAVED_TIME_DUPLICATED"));
    send(member, get(TIMES)).andExpect(jsonPath("$.result.length()").value(4));

    save(onboardedMember(), "06:00", "08:00").andExpect(status().isCreated());
  }

  @Test
  void savesAnotherTimeAfterDeletingOne() throws Exception {
    var member = onboardedMember();
    long first = savedId(member, "06:00", "08:00");
    save(member, "09:00", "10:00").andExpect(status().isCreated());
    save(member, "11:00", "12:00").andExpect(status().isCreated());
    save(member, "13:00", "14:00").andExpect(status().isCreated());

    send(member, delete(TIME, first))
        .andExpect(status().isNoContent())
        .andExpect(content().string(""));
    send(member, get(TIMES))
        .andExpect(jsonPath("$.result[*].startTime", contains("09:00", "11:00", "13:00")));

    save(member, "06:00", "08:00").andExpect(status().isCreated());
    send(member, get(TIMES))
        .andExpect(jsonPath("$.result[*].startTime", contains("09:00", "11:00", "13:00", "06:00")));
  }

  @Test
  void deletesOnlyMyOwnSavedTime() throws Exception {
    var member = onboardedMember();
    var other = onboardedMember();
    long mine = savedId(member, "06:00", "08:00");

    send(other, get(TIMES)).andExpect(jsonPath("$.result").isEmpty());
    send(other, delete(TIME, mine))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("SAVED_TIME_NOT_FOUND"));
    send(member, get(TIMES)).andExpect(jsonPath("$.result.length()").value(1));

    send(member, delete(TIME, mine)).andExpect(status().isNoContent());
    send(member, delete(TIME, mine))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("SAVED_TIME_NOT_FOUND"));
    send(member, delete(TIME, "abc")).andExpect(status().isBadRequest());
  }

  @ParameterizedTest
  @CsvSource({
      "16:30, 19:00", "16:00, 19:30", "16:00:00, 19:00", "9:00, 11:00", "24:00, 24:00",
      "16:00, 25:00", "16:00, 24:30", "16:00, 16:00", "19:00, 16:00", "'', 19:00", "16:00, ''"})
  void rejectsInvalidTimes(String startTime, String endTime) throws Exception {
    var member = onboardedMember();

    save(member, startTime, endTime)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON400"));

    send(member, get(TIMES)).andExpect(jsonPath("$.result").isEmpty());
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{}", "{\"startTime\": \"16:00\"}", "{\"endTime\": \"19:00\"}",
      "{\"startTime\": null, \"endTime\": \"19:00\"}", "{\"startTime\": 16, \"endTime\": 19}", ""})
  void rejectsIncompleteTimeRequests(String body) throws Exception {
    send(onboardedMember(), post(TIMES).contentType("application/json").content(body))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON400"));
  }

  @Test
  void countsTheTimeSavedByAnEarlierRequestThatIsNotCommittedYet() throws Exception {
    var member = onboardedMember();
    save(member, "06:00", "08:00").andExpect(status().isCreated());
    save(member, "09:00", "10:00").andExpect(status().isCreated());
    save(member, "11:00", "12:00").andExpect(status().isCreated());

    assertThat(statusAfterEarlierRequest(member,
        () -> insertTime(member, 780, 840),
        () -> save(member, "15:00", "16:00"))).isEqualTo(409);

    send(member, get(TIMES)).andExpect(jsonPath("$.result.length()").value(4));
  }

  @Test
  void acceptsTheFavoriteAddedByAnEarlierRequestThatIsNotCommittedYet() throws Exception {
    var member = onboardedMember();

    assertThat(statusAfterEarlierRequest(member,
        () -> jdbc.update("""
            insert into user_favorite_areas (user_id, area_id)
            select ?, id from areas where code = '11440'
            """, member.id()),
        () -> send(member, put(FAVORITE, "11440")))).isEqualTo(200);

    send(member, get(FAVORITES)).andExpect(jsonPath("$.result[*].code", contains("11440")));
  }

  @Test
  void databaseRejectsDuplicateAndInvalidTimes() throws Exception {
    var member = onboardedMember();
    save(member, "16:00", "19:00").andExpect(status().isCreated());

    assertThatThrownBy(() -> insertTime(member, 960, 1140))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("uk_user_saved_time_range");
    for (var range : List.of(List.of(-60, 60), List.of(600, 600), List.of(1380, 1500))) {
      assertThatThrownBy(() -> insertTime(member, range.get(0), range.get(1)))
          .isInstanceOf(DataIntegrityViolationException.class)
          .hasMessageContaining("ck_user_saved_time_range");
    }
  }

  @Test
  void savesRecentConditionsAndReplacesAllOfThem() throws Exception {
    var member = onboardedMember();
    requireEmpty(send(member, get(CONDITIONS)));

    requireSaved(putConditions(member, CONDITIONS_PAYLOAD));
    requireSaved(send(member, get(CONDITIONS)));
    requireEmpty(send(onboardedMember(), get(CONDITIONS)));

    putConditions(member, "{\"matchTypes\": [\"MIXED_DOUBLES\", \"RALLY\", \"RALLY\"], \"maxNtrp\": 4.0}")
        .andExpect(status().isOk());
    send(member, get(CONDITIONS))
        .andExpect(jsonPath("$.result.matchTypes", contains("RALLY", "MIXED_DOUBLES")))
        .andExpect(jsonPath("$.result.sameGenderOnly").value(false))
        .andExpect(jsonPath("$.result.minNtrp").value(nullValue()))
        .andExpect(jsonPath("$.result.maxNtrp").value(4.0));

    putConditions(member, "{\"minNtrp\": 1}").andExpect(status().isOk());
    send(member, get(CONDITIONS))
        .andExpect(jsonPath("$.result.matchTypes").isEmpty())
        .andExpect(jsonPath("$.result.minNtrp").value(1.0))
        .andExpect(jsonPath("$.result.maxNtrp").value(nullValue()));

    requireEmpty(putConditions(member,
        "{\"matchTypes\": null, \"sameGenderOnly\": null, \"minNtrp\": null, \"maxNtrp\": null}"));
    requireEmpty(send(member, get(CONDITIONS)));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{\"matchTypes\": [\"SINGLES\", \"MIXED_DOUBLES\"], \"sameGenderOnly\": true}",
      "{\"minNtrp\": 0.5}", "{\"maxNtrp\": 4.5}", "{\"minNtrp\": 2.3}", "{\"minNtrp\": 3.5, \"maxNtrp\": 3.0}",
      "{\"matchTypes\": [\"MENS_DOUBLES\"]}", "{\"matchTypes\": [null]}", "{\"sameGenderOnly\": 1}",
      "{\"maxNtrp\": \"4.0+\"}", ""})
  void rejectsInvalidRecentConditionsWithoutChangingSavedOnes(String body) throws Exception {
    var member = onboardedMember();
    putConditions(member, CONDITIONS_PAYLOAD).andExpect(status().isOk());

    putConditions(member, body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON400"));

    requireSaved(send(member, get(CONDITIONS)));
  }

  @Test
  void keepsRecentConditionsAndProfilePreferencesSeparate() throws Exception {
    var member = onboardedMember();
    send(member, put(ME + "/preferences").contentType("application/json")
        .content("{\"preferredMatchTypes\": [\"RALLY\"]}")).andExpect(status().isOk());

    requireEmpty(send(member, get(CONDITIONS)));
    putConditions(member, CONDITIONS_PAYLOAD).andExpect(status().isOk());
    send(member, get(ME))
        .andExpect(jsonPath("$.result.profile.preferredMatchTypes", contains("RALLY")))
        .andExpect(jsonPath("$.result.profile.sameGenderOnly").value(false))
        .andExpect(jsonPath("$.result.profile.ntrp").value("4.0+"));

    send(member, put(ME + "/preferences").contentType("application/json").content("{}"))
        .andExpect(status().isOk());
    requireSaved(send(member, get(CONDITIONS)));
  }

  @Test
  void acceptsSavedValuesInTheMatchListFilter() throws Exception {
    var member = onboardedMember();
    putConditions(member, CONDITIONS_PAYLOAD).andExpect(status().isOk());
    save(member, "21:00", "24:00").andExpect(status().isCreated());
    send(member, put(FAVORITE, "11440")).andExpect(status().isOk());

    String conditions = body(send(member, get(CONDITIONS)));
    String times = body(send(member, get(TIMES)));
    String favorites = body(send(member, get(FAVORITES)));

    send(member, get("/api/v1/matches")
        .param("matchTypes", JsonPath.<List<String>>read(conditions, "$.result.matchTypes").toArray(String[]::new))
        .param("sameGenderOnly", JsonPath.read(conditions, "$.result.sameGenderOnly").toString())
        .param("minNtrp", JsonPath.read(conditions, "$.result.minNtrp").toString())
        .param("maxNtrp", JsonPath.read(conditions, "$.result.maxNtrp").toString())
        .param("startTimeFrom", JsonPath.<String>read(times, "$.result[0].startTime"))
        .param("startTimeTo", JsonPath.<String>read(times, "$.result[0].endTime"))
        .param("areaCodes", JsonPath.<String>read(favorites, "$.result[0].code")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON200"));
  }

  @Test
  void replacesRecentConditionsSavedByAnEarlierRequestThatIsNotCommittedYet() throws Exception {
    var member = onboardedMember();

    assertThat(statusAfterEarlierRequest(member,
        () -> jdbc.update("""
            insert into user_recent_conditions (user_id, same_gender_only, created_at, updated_at)
            values (?, false, now(), now())
            """, member.id()),
        () -> putConditions(member, CONDITIONS_PAYLOAD))).isEqualTo(200);

    requireSaved(send(member, get(CONDITIONS)));
  }

  @Test
  void readsRecentConditionsAsOneSetWhileAnotherRequestReplacesThem() throws Exception {
    var member = onboardedMember();
    putConditions(member, CONDITIONS_PAYLOAD).andExpect(status().isOk());

    String conditions = responseAfterEarlierRequest(member,
        () -> {
          jdbc.execute("lock table user_recent_match_type in access exclusive mode");
          jdbc.update("update user_recent_conditions set same_gender_only = false where user_id = ?", member.id());
          jdbc.update("delete from user_recent_match_type where user_id = ?", member.id());
          jdbc.update("insert into user_recent_match_type (user_id, match_type) values (?, 'MIXED_DOUBLES')",
              member.id());
        },
        () -> send(member, get(CONDITIONS))).getContentAsString();

    assertThat(JsonPath.<List<String>>read(conditions, "$.result.matchTypes")).containsExactly("MIXED_DOUBLES");
    assertThat(JsonPath.<Boolean>read(conditions, "$.result.sameGenderOnly")).isFalse();
  }

  @Test
  void allowsOnlyOnboardedMembers() throws Exception {
    var pending = login();
    List<MockHttpServletRequestBuilder> forbidden = requests();
    for (var request : forbidden) {
      send(pending, request)
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.code").value("COMMON403"))
          .andExpect(jsonPath("$.message").value("온보딩을 완료한 회원만 이용할 수 있습니다."));
    }
    for (var request : requests()) {
      mvc.perform(request).andExpect(status().isUnauthorized());
    }
  }

  private List<MockHttpServletRequestBuilder> requests() {
    return List.of(
        get(FAVORITES), put(FAVORITE, "11440"), delete(FAVORITE, "11440"),
        get(TIMES), post(TIMES).contentType("application/json").content(body("16:00", "19:00")),
        delete(TIME, 1),
        get(CONDITIONS), put(CONDITIONS).contentType("application/json").content(CONDITIONS_PAYLOAD));
  }

  private int statusAfterEarlierRequest(Member member, Runnable earlier, Callable<ResultActions> request)
      throws Exception {
    return responseAfterEarlierRequest(member, earlier, request).getStatus();
  }

  private MockHttpServletResponse responseAfterEarlierRequest(
      Member member, Runnable earlier, Callable<ResultActions> request) throws Exception {
    try (var pool = Executors.newSingleThreadExecutor()) {
      var pending = new TransactionTemplate(transactions).execute(status -> {
        jdbc.queryForObject("select id from users where id = ? for update", Long.class, member.id());
        earlier.run();
        var response = pool.submit(request);
        await().alias("request waits for the user lock").pollInSameThread().atMost(10, TimeUnit.SECONDS)
            .until(() -> Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists (
                    select 1 from pg_stat_activity where pg_backend_pid() = any(pg_blocking_pids(pid))
                )
                """, Boolean.class)));
        return response;
      });
      return pending.get(15, TimeUnit.SECONDS).andReturn().getResponse();
    }
  }

  private void requireSaved(ResultActions response) throws Exception {
    response.andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON200"))
        .andExpect(jsonPath("$.result.matchTypes", contains("SINGLES", "DOUBLES")))
        .andExpect(jsonPath("$.result.sameGenderOnly").value(true))
        .andExpect(jsonPath("$.result.minNtrp").value(2.5))
        .andExpect(jsonPath("$.result.maxNtrp").value(3.5));
  }

  private void requireEmpty(ResultActions response) throws Exception {
    response.andExpect(status().isOk())
        .andExpect(content().json("""
            {"result": {"matchTypes": [], "sameGenderOnly": false, "minNtrp": null, "maxNtrp": null}}
            """));
  }

  private ResultActions putConditions(Member member, String body) throws Exception {
    return send(member, put(CONDITIONS).contentType("application/json").content(body));
  }

  private String body(ResultActions response) throws Exception {
    return response.andReturn().getResponse().getContentAsString();
  }

  private void insertTime(Member member, int startMinute, int endMinute) {
    jdbc.update("""
        insert into user_saved_time (user_id, start_minute, end_minute, created_at, updated_at)
        values (?, ?, ?, now(), now())
        """, member.id(), startMinute, endMinute);
  }

  private long savedId(Member member, String startTime, String endTime) throws Exception {
    String body = save(member, startTime, endTime).andExpect(status().isCreated())
        .andReturn().getResponse().getContentAsString();
    return JsonPath.<Number>read(body, "$.result.id").longValue();
  }

  private ResultActions save(Member member, String startTime, String endTime) throws Exception {
    return send(member, post(TIMES).contentType("application/json").content(body(startTime, endTime)));
  }

  private String body(String startTime, String endTime) {
    return "{\"startTime\": \"%s\", \"endTime\": \"%s\"}".formatted(startTime, endTime);
  }

  private ResultActions send(Member member, MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request.header("Authorization", member.bearer()));
  }

  private Member onboardedMember() throws Exception {
    var member = login();
    send(member, post(ME + "/onboarding").contentType("application/json").content("""
        {
          "nickname": "%s",
          "gender": "FEMALE",
          "ageGroup": "TWENTIES",
          "tennisStartedOn": "2024-11",
          "ntrp": "4.0+"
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
