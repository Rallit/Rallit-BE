package com.rallit.domain.user.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.rallit.domain.auth.dto.internal.SocialIdentity;
import com.rallit.domain.auth.model.LoginTarget;
import com.rallit.domain.auth.model.OAuthProvider;
import com.rallit.domain.auth.service.TokenSessionService;
import com.rallit.domain.user.service.UserRegistrationService;
import com.rallit.support.IntegrationTestSupport;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
class PlayerSearchIntegrationTest extends IntegrationTestSupport {
  private static final String PLAYERS = "/api/v1/users/players";
  private static final String MAPO = "11440";
  private static final String SEODAEMUN = "11410";
  private static final String GANGNAM = "11680";

  @Autowired MockMvc mvc;
  @Autowired UserRegistrationService users;
  @Autowired TokenSessionService sessions;
  @Autowired JdbcTemplate jdbc;

  @BeforeEach
  void hideMembersLeftByOtherTests() {
    jdbc.update("update users set proposal_enabled = false");
  }

  @Test
  void listsOnlyOtherActiveMembersWhoAcceptProposals() throws Exception {
    var viewer = player("3.0", true, "[\"" + MAPO + "\"]", "[\"WEEKEND_MORNING\"]");
    var older = player("2.5", true, "[\"" + MAPO + "\", \"" + SEODAEMUN + "\"]",
        "[\"WEEKEND_MORNING\", \"WEEKDAY_MORNING\"]");
    var newer = player("4.0+", true, "[]", "[\"WEEKEND_AFTERNOON\"]");
    player("3.0", false, "[\"" + MAPO + "\"]", "[\"WEEKEND_MORNING\"]");
    player("3.0", true, "[\"" + MAPO + "\"]", "[]");
    player("3.0", true, "[\"" + MAPO + "\"]", "[\"WEEKEND_MORNING\"]", "[]");
    var withdrawn = player("3.0", true, "[\"" + MAPO + "\"]", "[\"WEEKEND_MORNING\"]");
    jdbc.update("update users set status = 'WITHDRAWN' where id = ?", withdrawn.id());
    jdbc.update("update users set profile_image_key = 'profiles/sample.jpg' where id = ?",
        older.id());

    search(viewer, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON200"))
        .andExpect(jsonPath("$.result.totalElements").value(2))
        .andExpect(jsonPath("$.result.hasNext").value(false))
        .andExpect(jsonPath("$.result.items.length()").value(2))
        .andExpect(jsonPath("$.result.items[0].userId").value(newer.id()))
        .andExpect(jsonPath("$.result.items[0].nickname").value(newer.nickname()))
        .andExpect(jsonPath("$.result.items[0].ntrp").value("4.0+"))
        .andExpect(jsonPath("$.result.items[0].profileImageUrl").doesNotExist())
        .andExpect(jsonPath("$.result.items[0].activityAreas").isEmpty())
        .andExpect(jsonPath("$.result.items[0].preferredTimeSlots.length()").value(1))
        .andExpect(jsonPath("$.result.items[0].preferredTimeSlots[0]").value("WEEKEND_AFTERNOON"))
        .andExpect(jsonPath("$.result.items[1].userId").value(older.id()))
        .andExpect(jsonPath("$.result.items[1].ntrp").value("2.5"))
        .andExpect(jsonPath("$.result.items[1].experienceYears").isNumber())
        .andExpect(jsonPath("$.result.items[1].profileImageUrl")
            .value("/api/v1/users/" + older.id() + "/profile-image"))
        .andExpect(jsonPath("$.result.items[1].activityAreas[0].code").value(SEODAEMUN))
        .andExpect(jsonPath("$.result.items[1].activityAreas[0].name").value("서대문구"))
        .andExpect(jsonPath("$.result.items[1].activityAreas[1].code").value(MAPO))
        .andExpect(jsonPath("$.result.items[1].preferredTimeSlots[0]").value("WEEKDAY_MORNING"))
        .andExpect(jsonPath("$.result.items[1].preferredTimeSlots[1]").value("WEEKEND_MORNING"))
        .andExpect(jsonPath("$.result.items[1].email").doesNotExist())
        .andExpect(jsonPath("$.result.items[1].gender").doesNotExist());
  }

  @Test
  void filtersBySkillAreaAndTimeSlot() throws Exception {
    var viewer = player("3.0", false, "[]", "[]");
    var beginner = player("1.5", true, "[\"" + MAPO + "\"]", "[\"WEEKDAY_MORNING\"]");
    var middle = player("3.0", true, "[\"" + MAPO + "\", \"" + GANGNAM + "\"]",
        "[\"WEEKEND_MORNING\", \"WEEKEND_AFTERNOON\"]");
    var top = player("4.0+", true, "[\"" + GANGNAM + "\"]", "[\"WEEKEND_AFTERNOON\"]");

    search(viewer, "?minNtrp=2.5&maxNtrp=3.5")
        .andExpect(jsonPath("$.result.totalElements").value(1))
        .andExpect(jsonPath("$.result.items[0].userId").value(middle.id()));
    search(viewer, "?minNtrp=3.0")
        .andExpect(jsonPath("$.result.totalElements").value(2))
        .andExpect(jsonPath("$.result.items[0].userId").value(top.id()))
        .andExpect(jsonPath("$.result.items[1].userId").value(middle.id()));
    search(viewer, "?maxNtrp=1.5")
        .andExpect(jsonPath("$.result.totalElements").value(1))
        .andExpect(jsonPath("$.result.items[0].userId").value(beginner.id()));
    search(viewer, "?minNtrp=4&maxNtrp=4.0")
        .andExpect(jsonPath("$.result.totalElements").value(1))
        .andExpect(jsonPath("$.result.items[0].userId").value(top.id()));

    search(viewer, "?areaCodes=" + MAPO)
        .andExpect(jsonPath("$.result.totalElements").value(2))
        .andExpect(jsonPath("$.result.items[0].userId").value(middle.id()))
        .andExpect(jsonPath("$.result.items[0].activityAreas.length()").value(2))
        .andExpect(jsonPath("$.result.items[1].userId").value(beginner.id()));
    search(viewer, "?areaCodes=" + MAPO + "," + GANGNAM)
        .andExpect(jsonPath("$.result.totalElements").value(3));
    search(viewer, "?areaCodes=" + GANGNAM + "&areaCodes=" + MAPO + "&areaCodes=" + MAPO)
        .andExpect(jsonPath("$.result.totalElements").value(3));
    search(viewer, "?areaCodes=" + SEODAEMUN)
        .andExpect(jsonPath("$.result.totalElements").value(0))
        .andExpect(jsonPath("$.result.items").isEmpty());

    search(viewer, "?timeSlots=WEEKEND_AFTERNOON")
        .andExpect(jsonPath("$.result.totalElements").value(2))
        .andExpect(jsonPath("$.result.items[1].preferredTimeSlots.length()").value(2));
    search(viewer, "?timeSlots=WEEKDAY_MORNING&timeSlots=WEEKEND_MORNING")
        .andExpect(jsonPath("$.result.totalElements").value(2))
        .andExpect(jsonPath("$.result.items[0].userId").value(middle.id()))
        .andExpect(jsonPath("$.result.items[1].userId").value(beginner.id()));
    search(viewer, "?timeSlots=WEEKDAY_AFTERNOON")
        .andExpect(jsonPath("$.result.totalElements").value(0));

    search(viewer, "?minNtrp=2.0&areaCodes=" + GANGNAM + "&timeSlots=WEEKEND_MORNING")
        .andExpect(jsonPath("$.result.totalElements").value(1))
        .andExpect(jsonPath("$.result.items[0].userId").value(middle.id()));
    search(viewer, "?maxNtrp=2.0&areaCodes=" + GANGNAM)
        .andExpect(jsonPath("$.result.totalElements").value(0));

    search(viewer, "?areaCodes=" + MAPO + "," + GANGNAM + "&size=1")
        .andExpect(jsonPath("$.result.totalElements").value(3))
        .andExpect(jsonPath("$.result.hasNext").value(true))
        .andExpect(jsonPath("$.result.items.length()").value(1))
        .andExpect(jsonPath("$.result.items[0].userId").value(top.id()));
    search(viewer, "?minNtrp=&maxNtrp=&areaCodes=&timeSlots=")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.totalElements").value(3));
  }

  @Test
  void returnsPlayersPageByPage() throws Exception {
    var viewer = player("3.0", true, "[]", "[\"WEEKEND_MORNING\"]");
    var first = player("3.0", true, "[]", "[\"WEEKEND_MORNING\"]");
    var second = player("3.0", true, "[]", "[\"WEEKEND_MORNING\"]");
    var third = player("3.0", true, "[]", "[\"WEEKEND_MORNING\"]");

    search(viewer, "?size=2")
        .andExpect(jsonPath("$.result.page").value(0))
        .andExpect(jsonPath("$.result.size").value(2))
        .andExpect(jsonPath("$.result.totalElements").value(3))
        .andExpect(jsonPath("$.result.hasNext").value(true))
        .andExpect(jsonPath("$.result.items[0].userId").value(third.id()))
        .andExpect(jsonPath("$.result.items[1].userId").value(second.id()));
    search(viewer, "?size=2&page=1")
        .andExpect(jsonPath("$.result.hasNext").value(false))
        .andExpect(jsonPath("$.result.items.length()").value(1))
        .andExpect(jsonPath("$.result.items[0].userId").value(first.id()));
    search(viewer, "?size=2&page=2")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.totalElements").value(3))
        .andExpect(jsonPath("$.result.items").isEmpty());
    search(viewer, "")
        .andExpect(jsonPath("$.result.size").value(20));
  }

  @Test
  void rejectsInvalidFilters() throws Exception {
    var viewer = player("3.0", true, "[]", "[]");

    for (String query : new String[] {
        "?minNtrp=2.3", "?maxNtrp=4.5", "?minNtrp=0.5", "?minNtrp=3.5&maxNtrp=3.0"}) {
      search(viewer, query)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("COMMON400"))
          .andExpect(jsonPath("$.message").value(
              "NTRP는 1.0부터 4.0까지 0.5 단위로, 최솟값이 최댓값보다 크지 않게 입력해 주세요."));
    }
    search(viewer, "?areaCodes=99999")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("활동 지역을 확인해 주세요."));
    for (String query : new String[] {
        "?minNtrp=abc", "?timeSlots=WEEKDAY_NIGHT", "?timeSlots=WEEKEND_MORNING,",
        "?areaCodes=" + MAPO + ",", "?areaCodes=" + "11440,".repeat(26),
        "?size=0", "?size=51", "?page=-1", "?page=10001"}) {
      search(viewer, query)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("COMMON400"));
    }
  }

  @Test
  void letsMembersWithoutPreferencesSearchAndViewProfiles() throws Exception {
    var viewer = onboarded("3.0");
    var target = player("3.0", true, "[]", "[\"WEEKEND_MORNING\"]");

    search(viewer, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.totalElements").value(1))
        .andExpect(jsonPath("$.result.items[0].userId").value(target.id()));
    profile(viewer, target.id())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.proposalAvailable").value(true));
    profile(target, viewer.id())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.proposalAvailable").value(false))
        .andExpect(jsonPath("$.result.preferredMatchTypes").isEmpty());
  }

  @Test
  void allowsSearchOnlyAfterOnboarding() throws Exception {
    var pending = login();

    search(pending, "")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMMON403"))
        .andExpect(jsonPath("$.message").value("온보딩을 완료한 회원만 이용할 수 있습니다."));
    mvc.perform(get(PLAYERS)).andExpect(status().isUnauthorized());
  }

  @Test
  void showsPublicProfileWithoutPrivateFields() throws Exception {
    var viewer = player("3.0", false, "[]", "[]");
    var target = player("4.0+", true, "[\"" + MAPO + "\", \"" + SEODAEMUN + "\"]",
        "[\"WEEKEND_MORNING\"]");
    jdbc.update("update users set profile_image_key = 'profiles/sample.jpg' where id = ?",
        target.id());

    profile(viewer, target.id())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON200"))
        .andExpect(jsonPath("$.result.userId").value(target.id()))
        .andExpect(jsonPath("$.result.nickname").value(target.nickname()))
        .andExpect(jsonPath("$.result.profileImageUrl")
            .value("/api/v1/users/" + target.id() + "/profile-image"))
        .andExpect(jsonPath("$.result.gender").value("FEMALE"))
        .andExpect(jsonPath("$.result.ageGroup").value("TWENTIES"))
        .andExpect(jsonPath("$.result.experienceYears").isNumber())
        .andExpect(jsonPath("$.result.ntrp").value("4.0+"))
        .andExpect(jsonPath("$.result.preferredMatchTypes[0]").value("DOUBLES"))
        .andExpect(jsonPath("$.result.activityAreas[0].code").value(SEODAEMUN))
        .andExpect(jsonPath("$.result.activityAreas[0].name").value("서대문구"))
        .andExpect(jsonPath("$.result.activityAreas[1].name").value("마포구"))
        .andExpect(jsonPath("$.result.preferredTimeSlots[0]").value("WEEKEND_MORNING"))
        .andExpect(jsonPath("$.result.proposalAvailable").value(true))
        .andExpect(jsonPath("$.result.proposalEnabled").doesNotExist())
        .andExpect(jsonPath("$.result.email").doesNotExist())
        .andExpect(jsonPath("$.result.tennisStartedOn").doesNotExist())
        .andExpect(jsonPath("$.result.sameGenderOnly").doesNotExist())
        .andExpect(jsonPath("$.result.role").doesNotExist());

    profile(target, viewer.id())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.proposalAvailable").value(false))
        .andExpect(jsonPath("$.result.profileImageUrl").doesNotExist())
        .andExpect(jsonPath("$.result.activityAreas").isEmpty());
    profile(viewer, viewer.id())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.userId").value(viewer.id()));
  }

  @Test
  void marksProposalUnavailableUntilTimeSlotsAndMatchTypesAreFilled() throws Exception {
    var viewer = player("3.0", false, "[]", "[]");
    var noTimeSlots = player("3.0", true, "[\"" + MAPO + "\"]", "[]");
    var noMatchTypes = player("3.0", true, "[]", "[\"WEEKEND_MORNING\"]", "[]");
    var ready = player("3.0", true, "[]", "[\"WEEKEND_MORNING\"]");

    profile(viewer, noTimeSlots.id())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.proposalAvailable").value(false))
        .andExpect(jsonPath("$.result.preferredMatchTypes[0]").value("DOUBLES"))
        .andExpect(jsonPath("$.result.preferredTimeSlots").isEmpty());
    profile(viewer, noMatchTypes.id())
        .andExpect(jsonPath("$.result.proposalAvailable").value(false))
        .andExpect(jsonPath("$.result.preferredMatchTypes").isEmpty());
    profile(viewer, ready.id())
        .andExpect(jsonPath("$.result.proposalAvailable").value(true));
    search(viewer, "")
        .andExpect(jsonPath("$.result.totalElements").value(1))
        .andExpect(jsonPath("$.result.items[0].userId").value(ready.id()));
  }

  @Test
  void hidesProfilesOfMembersWhoAreNotActive() throws Exception {
    var viewer = player("3.0", true, "[]", "[]");
    var withdrawn = player("3.0", true, "[]", "[]");
    jdbc.update("update users set status = 'WITHDRAWN' where id = ?", withdrawn.id());
    var pending = login();

    for (long id : new long[] {withdrawn.id(), pending.id(), Long.MAX_VALUE}) {
      profile(viewer, id)
          .andExpect(status().isNotFound())
          .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"))
          .andExpect(jsonPath("$.message").value("회원을 찾을 수 없습니다."));
    }
    mvc.perform(get("/api/v1/users/abc/profile").header("Authorization", viewer.bearer()))
        .andExpect(status().isBadRequest());

    profile(pending, viewer.id())
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMMON403"));
    mvc.perform(get("/api/v1/users/" + viewer.id() + "/profile"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void listsNewMemberOncePreferencesAreFilledWithoutTouchingProposalSetting() throws Exception {
    var viewer = player("3.0", false, "[]", "[]");
    var newcomer = onboarded("3.0");
    search(viewer, "").andExpect(jsonPath("$.result.totalElements").value(0));

    mvc.perform(put("/api/v1/users/me/preferences").header("Authorization", newcomer.bearer())
            .contentType("application/json").content("""
                {"preferredMatchTypes": ["DOUBLES"], "preferredTimeSlots": ["WEEKEND_MORNING"]}
                """))
        .andExpect(status().isOk());

    search(viewer, "")
        .andExpect(jsonPath("$.result.totalElements").value(1))
        .andExpect(jsonPath("$.result.items[0].userId").value(newcomer.id()));
    profile(viewer, newcomer.id())
        .andExpect(jsonPath("$.result.proposalAvailable").value(true));
  }

  private ResultActions profile(Member member, long userId) throws Exception {
    return mvc.perform(get("/api/v1/users/" + userId + "/profile")
        .header("Authorization", member.bearer()));
  }

  private ResultActions search(Member member, String query) throws Exception {
    return mvc.perform(get(PLAYERS + query).header("Authorization", member.bearer()));
  }

  private Member player(String ntrp, boolean proposalEnabled, String areaCodes, String timeSlots)
      throws Exception {
    return player(ntrp, proposalEnabled, areaCodes, timeSlots, "[\"DOUBLES\"]");
  }

  private Member player(String ntrp, boolean proposalEnabled, String areaCodes, String timeSlots,
      String matchTypes) throws Exception {
    var member = onboarded(ntrp);
    mvc.perform(put("/api/v1/users/me/preferences").header("Authorization", member.bearer())
            .contentType("application/json").content("""
                {
                  "preferredMatchTypes": %s,
                  "activityAreaCodes": %s,
                  "preferredTimeSlots": %s,
                  "proposalEnabled": %s
                }
                """.formatted(matchTypes, areaCodes, timeSlots, proposalEnabled)))
        .andExpect(status().isOk());
    return member;
  }

  private Member onboarded(String ntrp) throws Exception {
    var member = login();
    mvc.perform(post("/api/v1/users/me/onboarding").header("Authorization", member.bearer())
            .contentType("application/json").content("""
                {
                  "nickname": "%s",
                  "gender": "FEMALE",
                  "ageGroup": "TWENTIES",
                  "tennisStartedOn": "2024-11",
                  "ntrp": "%s"
                }
                """.formatted(member.nickname(), ntrp)))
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
