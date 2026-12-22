package com.rallit.domain.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
class ProfileSettingsIntegrationTest extends IntegrationTestSupport {
  private static final String ME = "/api/v1/users/me";
  private static final String PREFERENCES = "/api/v1/users/me/preferences";
  private static final String PROPOSAL_SETTING = "/api/v1/users/me/proposal-setting";
  private static final String PREFERENCES_PAYLOAD = """
      {
        "sameGenderOnly": false,
        "preferredMatchTypes": ["DOUBLES", "RALLY"],
        "activityAreaCodes": ["11440", "11410"],
        "preferredTimeSlots": ["WEEKEND_MORNING"]
      }
      """;

  @Autowired MockMvc mvc;
  @Autowired UserRegistrationService users;
  @Autowired TokenSessionService sessions;
  @Autowired JdbcTemplate jdbc;

  @Test
  void savesMatchPreferencesLeftEmptyAtOnboarding() throws Exception {
    var member = onboardedMember();

    send(member, PREFERENCES, PREFERENCES_PAYLOAD)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON200"))
        .andExpect(jsonPath("$.result.profile.sameGenderOnly").value(false))
        .andExpect(jsonPath("$.result.profile.preferredMatchTypes[0]").value("RALLY"))
        .andExpect(jsonPath("$.result.profile.preferredMatchTypes[1]").value("DOUBLES"))
        .andExpect(jsonPath("$.result.profile.activityAreaCodes[0]").value("11410"))
        .andExpect(jsonPath("$.result.profile.activityAreaCodes[1]").value("11440"))
        .andExpect(jsonPath("$.result.profile.preferredTimeSlots[0]").value("WEEKEND_MORNING"))
        .andExpect(jsonPath("$.result.profile.ntrp").value("4.0+"));

    mvc.perform(get(ME).header("Authorization", member.bearer()))
        .andExpect(jsonPath("$.result.profile.preferredMatchTypes.length()").value(2))
        .andExpect(jsonPath("$.result.profile.activityAreaCodes.length()").value(2));
    assertThat(storedSelectionCounts(member)).containsExactly(2L, 2L, 1L);
  }

  @Test
  void replacesSavedPreferencesWithTheSubmittedOnes() throws Exception {
    var member = onboardedMember();
    send(member, PREFERENCES, PREFERENCES_PAYLOAD).andExpect(status().isOk());

    send(member, PREFERENCES, """
        {
          "sameGenderOnly": true,
          "preferredMatchTypes": ["SINGLES"],
          "activityAreaCodes": ["11680", "11680"],
          "preferredTimeSlots": ["WEEKDAY_MORNING", "WEEKDAY_AFTERNOON"]
        }
        """)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.profile.sameGenderOnly").value(true))
        .andExpect(jsonPath("$.result.profile.preferredMatchTypes.length()").value(1))
        .andExpect(jsonPath("$.result.profile.preferredMatchTypes[0]").value("SINGLES"))
        .andExpect(jsonPath("$.result.profile.activityAreaCodes.length()").value(1))
        .andExpect(jsonPath("$.result.profile.activityAreaCodes[0]").value("11680"))
        .andExpect(jsonPath("$.result.profile.preferredTimeSlots.length()").value(2));
    assertThat(storedSelectionCounts(member)).containsExactly(1L, 1L, 2L);

    send(member, PREFERENCES, """
        {"sameGenderOnly": null, "preferredMatchTypes": []}
        """)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.profile.sameGenderOnly").value(false))
        .andExpect(jsonPath("$.result.profile.preferredMatchTypes").isEmpty())
        .andExpect(jsonPath("$.result.profile.activityAreaCodes").isEmpty())
        .andExpect(jsonPath("$.result.profile.preferredTimeSlots").isEmpty());
    assertThat(storedSelectionCounts(member)).containsExactly(0L, 0L, 0L);
  }

  @Test
  void rejectsInvalidPreferencesWithoutChangingSavedOnes() throws Exception {
    var member = onboardedMember();
    send(member, PREFERENCES, PREFERENCES_PAYLOAD).andExpect(status().isOk());

    send(member, PREFERENCES, PREFERENCES_PAYLOAD
        .replace("false", "true").replace("DOUBLES", "MIXED_DOUBLES"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON400"))
        .andExpect(jsonPath("$.message").value("동성만 매칭과 혼합복식은 함께 선택할 수 없습니다."));
    send(member, PREFERENCES, PREFERENCES_PAYLOAD
        .replace("\"11440\", \"11410\"", "\"11440\", \"11410\", \"11680\", \"11110\""))
        .andExpect(status().isBadRequest());
    send(member, PREFERENCES, PREFERENCES_PAYLOAD.replace("11440", "99999"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("활동 지역을 확인해 주세요."));
    send(member, PREFERENCES, PREFERENCES_PAYLOAD.replace("11440", "1144"))
        .andExpect(status().isBadRequest());
    send(member, PREFERENCES, PREFERENCES_PAYLOAD.replace("\"RALLY\"", "null"))
        .andExpect(status().isBadRequest());
    send(member, PREFERENCES, PREFERENCES_PAYLOAD.replace("\"WEEKEND_MORNING\"", "null"))
        .andExpect(status().isBadRequest());
    send(member, PREFERENCES, PREFERENCES_PAYLOAD.replace("RALLY", "MENS_DOUBLES"))
        .andExpect(status().isBadRequest());
    send(member, PREFERENCES, PREFERENCES_PAYLOAD.replace("false", "0"))
        .andExpect(status().isBadRequest());
    send(member, PREFERENCES, PREFERENCES_PAYLOAD.replace("\"11440\"", "11440"))
        .andExpect(status().isBadRequest());

    mvc.perform(get(ME).header("Authorization", member.bearer()))
        .andExpect(jsonPath("$.result.profile.sameGenderOnly").value(false))
        .andExpect(jsonPath("$.result.profile.preferredMatchTypes[1]").value("DOUBLES"));
    assertThat(storedSelectionCounts(member)).containsExactly(2L, 2L, 1L);
  }

  @Test
  void turnsProposalSettingOffAndOnStartingFromOn() throws Exception {
    var member = onboardedMember();
    mvc.perform(get(ME).header("Authorization", member.bearer()))
        .andExpect(jsonPath("$.result.proposalEnabled").value(true));

    send(member, PROPOSAL_SETTING, "{\"proposalEnabled\": false}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("COMMON200"))
        .andExpect(jsonPath("$.result.proposalEnabled").value(false));
    send(member, PROPOSAL_SETTING, "{\"proposalEnabled\": false}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.proposalEnabled").value(false));
    mvc.perform(get(ME).header("Authorization", member.bearer()))
        .andExpect(jsonPath("$.result.proposalEnabled").value(false));

    send(member, PROPOSAL_SETTING, "{}").andExpect(status().isBadRequest());
    send(member, PROPOSAL_SETTING, "{\"proposalEnabled\": null}")
        .andExpect(status().isBadRequest());
    send(member, PROPOSAL_SETTING, "{\"proposalEnabled\": 1}")
        .andExpect(status().isBadRequest());
    send(member, PROPOSAL_SETTING, "{\"proposalEnabled\": \"true\"}")
        .andExpect(status().isBadRequest());
    assertThat(storedProposalEnabled(member)).isFalse();

    send(member, PROPOSAL_SETTING, "{\"proposalEnabled\": true}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.proposalEnabled").value(true));
    assertThat(storedProposalEnabled(member)).isTrue();
  }

  @Test
  void keepsPreferencesWhenProposalSettingChanges() throws Exception {
    var member = onboardedMember();
    send(member, PREFERENCES, PREFERENCES_PAYLOAD).andExpect(status().isOk());

    send(member, PROPOSAL_SETTING, "{\"proposalEnabled\": false}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.profile.preferredMatchTypes.length()").value(2));
    send(member, PREFERENCES, "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.proposalEnabled").value(false));
  }

  @Test
  void savesProposalSettingTogetherWithPreferences() throws Exception {
    var member = onboardedMember();
    String withProposal = PREFERENCES_PAYLOAD.replace(
        "\"sameGenderOnly\": false,", "\"sameGenderOnly\": false, \"proposalEnabled\": %s,");

    send(member, PREFERENCES, withProposal.formatted(false))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.proposalEnabled").value(false))
        .andExpect(jsonPath("$.result.profile.preferredMatchTypes.length()").value(2));
    assertThat(storedProposalEnabled(member)).isFalse();
    assertThat(storedSelectionCounts(member)).containsExactly(2L, 2L, 1L);

    send(member, PREFERENCES, withProposal.formatted(true))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.proposalEnabled").value(true));
    assertThat(storedProposalEnabled(member)).isTrue();
  }

  @Test
  void keepsProposalSettingWhenPreferencesOmitIt() throws Exception {
    var member = onboardedMember();
    send(member, PREFERENCES, PREFERENCES_PAYLOAD)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.proposalEnabled").value(true));
    send(member, PROPOSAL_SETTING, "{\"proposalEnabled\": false}").andExpect(status().isOk());

    send(member, PREFERENCES, PREFERENCES_PAYLOAD)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.proposalEnabled").value(false));
    send(member, PREFERENCES, PREFERENCES_PAYLOAD.replace(
        "\"sameGenderOnly\": false,", "\"sameGenderOnly\": false, \"proposalEnabled\": null,"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.proposalEnabled").value(false));
    assertThat(storedProposalEnabled(member)).isFalse();
  }

  @Test
  void savesNeitherPreferencesNorProposalSettingWhenPreferencesAreInvalid() throws Exception {
    var member = onboardedMember();

    send(member, PREFERENCES, """
        {
          "sameGenderOnly": true,
          "preferredMatchTypes": ["MIXED_DOUBLES"],
          "proposalEnabled": false
        }
        """).andExpect(status().isBadRequest());
    send(member, PREFERENCES, PREFERENCES_PAYLOAD.replace(
        "\"sameGenderOnly\": false,", "\"sameGenderOnly\": false, \"proposalEnabled\": 0,"))
        .andExpect(status().isBadRequest());

    assertThat(storedProposalEnabled(member)).isTrue();
    assertThat(storedSelectionCounts(member)).containsExactly(0L, 0L, 0L);
  }

  @Test
  void allowsProfileSettingsOnlyAfterOnboarding() throws Exception {
    var pending = login();
    mvc.perform(get(ME).header("Authorization", pending.bearer()))
        .andExpect(jsonPath("$.result.proposalEnabled").value(true));

    send(pending, PREFERENCES, PREFERENCES_PAYLOAD)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMMON403"))
        .andExpect(jsonPath("$.message").value("온보딩을 완료한 회원만 이용할 수 있습니다."));
    send(pending, PROPOSAL_SETTING, "{\"proposalEnabled\": false}")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMMON403"));
    assertThat(storedSelectionCounts(pending)).containsExactly(0L, 0L, 0L);
    assertThat(storedProposalEnabled(pending)).isTrue();

    mvc.perform(put(PREFERENCES).contentType("application/json").content(PREFERENCES_PAYLOAD))
        .andExpect(status().isUnauthorized());
    mvc.perform(put(PROPOSAL_SETTING).contentType("application/json")
            .content("{\"proposalEnabled\": true}"))
        .andExpect(status().isUnauthorized());
  }

  private List<Long> storedSelectionCounts(Member member) {
    return List.of(
        count("user_preferred_match_type", member),
        count("user_activity_areas", member),
        count("user_preferred_time_slot", member));
  }

  private Long count(String table, Member member) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM " + table + " WHERE user_id = ?", Long.class, member.id());
  }

  private Boolean storedProposalEnabled(Member member) {
    return jdbc.queryForObject(
        "SELECT proposal_enabled FROM users WHERE id = ?", Boolean.class, member.id());
  }

  private ResultActions send(Member member, String path, String body) throws Exception {
    return mvc.perform(put(path).header("Authorization", member.bearer())
        .contentType("application/json").content(body));
  }

  private Member onboardedMember() throws Exception {
    var member = login();
    mvc.perform(post("/api/v1/users/me/onboarding").header("Authorization", member.bearer())
            .contentType("application/json").content("""
                {
                  "nickname": "%s",
                  "gender": "FEMALE",
                  "ageGroup": "TWENTIES",
                  "tennisStartedOn": "2024-11",
                  "ntrp": "4.0+"
                }
                """.formatted(member.nickname())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.profile.preferredMatchTypes").isEmpty());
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
