package com.rallit.domain.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@AutoConfigureMockMvc
class RefundAccountIntegrationTest extends IntegrationTestSupport {
  private static final String PATH = "/api/v1/users/me/refund-account";
  private static final String ACCOUNT = "/api/v1/users/me/account";

  @Autowired MockMvc mvc;
  @Autowired UserRegistrationService users;
  @Autowired TokenSessionService sessions;
  @Autowired JdbcTemplate jdbc;

  @Test
  void registersChangesDeletesAndRegistersAgain() throws Exception {
    var member = onboardedMember();
    find(member).andExpect(status().isOk())
        .andExpect(jsonPath("$.result.account").value(nullValue()));

    save(member, "SHINHAN", "110-123-456789", " 정은수 ").andExpect(status().isOk())
        .andExpect(jsonPath("$.result.account.bank").value("SHINHAN"))
        .andExpect(jsonPath("$.result.account.bankName").value("신한은행"))
        .andExpect(jsonPath("$.result.account.accountNumber").value("110123456789"))
        .andExpect(jsonPath("$.result.account.accountHolder").value("정은수"));
    find(member).andExpect(jsonPath("$.result.account.accountNumber").value("110123456789"));

    save(member, "TOSS_BANK", "100012345678", "김하린").andExpect(status().isOk());
    find(member).andExpect(jsonPath("$.result.account.bank").value("TOSS_BANK"))
        .andExpect(jsonPath("$.result.account.accountNumber").value("100012345678"))
        .andExpect(jsonPath("$.result.account.accountHolder").value("김하린"));
    assertThat(storedNumbers(member)).hasSize(1);

    remove(member).andExpect(status().isNoContent());
    remove(member).andExpect(status().isNoContent());
    find(member).andExpect(jsonPath("$.result.account").value(nullValue()));
    assertThat(storedNumbers(member)).isEmpty();

    save(member, "KOOKMIN", "74320212345678", "정은수").andExpect(status().isOk());
    find(member).andExpect(jsonPath("$.result.account.accountNumber").value("74320212345678"));
  }

  @Test
  void storesOnlyTheEncryptedAccountNumber() throws Exception {
    var member = onboardedMember();
    save(member, "SHINHAN", "110123456789", "정은수").andExpect(status().isOk());

    assertThat(storedNumbers(member)).singleElement().asString().doesNotContain("110123456789");
  }

  @Test
  void keepsAccountsOfOtherMembers() throws Exception {
    var member = onboardedMember();
    var other = onboardedMember();
    save(member, "SHINHAN", "110123456789", "정은수").andExpect(status().isOk());
    find(other).andExpect(jsonPath("$.result.account").value(nullValue()));

    save(other, "HANA", "12345678901234", "김하린").andExpect(status().isOk());
    remove(other).andExpect(status().isNoContent());

    find(member).andExpect(jsonPath("$.result.account.accountNumber").value("110123456789"));
  }

  @Test
  void keepsOneAccountWhenRegisteredAtTheSameTime() throws Exception {
    var member = onboardedMember();
    var barrier = new CyclicBarrier(2);
    List<Callable<Integer>> requests = new ArrayList<>();
    for (String number : List.of("110123456789", "110987654321")) {
      requests.add(() -> {
        barrier.await();
        return save(member, "SHINHAN", number, "정은수").andReturn().getResponse().getStatus();
      });
    }
    try (var executor = Executors.newFixedThreadPool(2)) {
      for (var response : executor.invokeAll(requests)) {
        assertThat(response.get()).isEqualTo(200);
      }
    }
    assertThat(storedNumbers(member)).hasSize(1);
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{}",
      "{\"accountNumber\": \"110123456789\", \"accountHolder\": \"정은수\"}",
      "{\"bank\": \"SHINHAN\", \"accountHolder\": \"정은수\"}",
      "{\"bank\": \"SHINHAN\", \"accountNumber\": \"110123456789\"}",
      "{\"bank\": \"UNKNOWN\", \"accountNumber\": \"110123456789\", \"accountHolder\": \"정은수\"}",
      "{\"bank\": \"SHINHAN\", \"accountNumber\": \"123456789\", \"accountHolder\": \"정은수\"}",
      "{\"bank\": \"SHINHAN\", \"accountNumber\": \"12345678901234567\", \"accountHolder\": \"정은수\"}",
      "{\"bank\": \"SHINHAN\", \"accountNumber\": \"110--123456789\", \"accountHolder\": \"정은수\"}",
      "{\"bank\": \"SHINHAN\", \"accountNumber\": \"11012345678a\", \"accountHolder\": \"정은수\"}",
      "{\"bank\": \"SHINHAN\", \"accountNumber\": \"110123456789\", \"accountHolder\": \"  \"}",
      "{\"bank\": \"SHINHAN\", \"accountNumber\": \"110123456789\", \"accountHolder\": \"정\\u0000은수\"}",
      "{\"bank\": \"SHINHAN\", \"accountNumber\": \"110123456789\", \"accountHolder\": \"정\\n은수\"}"
  })
  void rejectsInvalidAccountsWithoutChangingTheSavedOne(String body) throws Exception {
    var member = onboardedMember();
    save(member, "HANA", "12345678901234", "김하린").andExpect(status().isOk());

    send(member, body).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON400"));

    find(member).andExpect(jsonPath("$.result.account.accountNumber").value("12345678901234"));
  }

  @Test
  void limitsTheLengthOfTheAccountHolder() throws Exception {
    var member = onboardedMember();
    save(member, "HANA", "12345678901234", "가".repeat(50)).andExpect(status().isOk());
    save(member, "HANA", "12345678901234", "가".repeat(51)).andExpect(status().isBadRequest());
  }

  @Test
  void allowsRefundAccountsOnlyAfterOnboarding() throws Exception {
    var pending = login(OAuthProvider.KAKAO);
    find(pending).andExpect(status().isForbidden());
    save(pending, "HANA", "12345678901234", "김하린").andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMMON403"));
    remove(pending).andExpect(status().isForbidden());

    mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
    mvc.perform(put(PATH).contentType("application/json").content("{}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(delete(PATH)).andExpect(status().isUnauthorized());
  }

  @ParameterizedTest
  @EnumSource(OAuthProvider.class)
  void showsLoginMethodEmailAndJoinedDateInSeoul(OAuthProvider provider) throws Exception {
    var member = login(provider);
    jdbc.update("UPDATE users SET created_at = ? WHERE id = ?",
        Timestamp.from(Instant.parse("2026-11-22T15:00:00Z")), member.id());

    mvc.perform(get(ACCOUNT).header("Authorization", member.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.provider").value(provider.name()))
        .andExpect(jsonPath("$.result.email").value(member.email()))
        .andExpect(jsonPath("$.result.joinedOn").value("2026-11-23"));
    mvc.perform(get(ACCOUNT)).andExpect(status().isUnauthorized());
  }

  private ResultActions find(Member member) throws Exception {
    return mvc.perform(get(PATH).header("Authorization", member.bearer()));
  }

  private ResultActions save(Member member, String bank, String number, String holder) throws Exception {
    return send(member, """
        {"bank": "%s", "accountNumber": "%s", "accountHolder": "%s"}
        """.formatted(bank, number, holder));
  }

  private ResultActions send(Member member, String body) throws Exception {
    return mvc.perform(put(PATH).header("Authorization", member.bearer())
        .contentType("application/json").content(body));
  }

  private ResultActions remove(Member member) throws Exception {
    return mvc.perform(delete(PATH).header("Authorization", member.bearer()));
  }

  private List<String> storedNumbers(Member member) {
    return jdbc.queryForList(
        "SELECT account_number FROM user_refund_account WHERE user_id = ?", String.class, member.id());
  }

  private Member onboardedMember() throws Exception {
    var member = login(OAuthProvider.KAKAO);
    mvc.perform(post("/api/v1/users/me/onboarding").header("Authorization", member.bearer())
            .contentType("application/json").content("""
                {
                  "nickname": "%s",
                  "gender": "FEMALE",
                  "ageGroup": "TWENTIES",
                  "tennisStartedOn": "2024-11",
                  "ntrp": "2.5"
                }
                """.formatted(member.nickname())))
        .andExpect(status().isOk());
    return member;
  }

  private Member login(OAuthProvider provider) {
    String subject = UUID.randomUUID().toString();
    String email = subject + "@example.test";
    var user = users.getOrCreateUser(new SocialIdentity(provider, subject, email, true, null));
    return new Member(user.getId(), user.getNickname(), email,
        "Bearer " + sessions.login(user.getId(), LoginTarget.SERVICE).accessToken());
  }

  private record Member(long id, String nickname, String email, String bearer) {}
}
