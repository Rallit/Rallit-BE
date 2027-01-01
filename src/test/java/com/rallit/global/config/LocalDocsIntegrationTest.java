package com.rallit.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "RALLIT_ENV_FILE=.env.test-disabled")
@ActiveProfiles("local")
@AutoConfigureMockMvc
class LocalDocsIntegrationTest extends IntegrationTestSupport {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;

  @Test
  void swaggerDocumentsSocialLoginAndSeparatesAdminOperations() throws Exception {
    mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tags[*].name",
            containsInAnyOrder("인증", "회원", "환불 계좌", "플레이어", "홈 필터", "매치 조회", "코트", "이미지 업로드", "매치 추천", "매치 참가 신청", "호스트 - 참가 신청자 관리", "호스트 - 매치 관리", "운영자", "매치 개설", "경기 제안", "경기 결과", "랭킹", "알림", "웹 푸시")))
        .andExpect(jsonPath("$.paths['/api/v1/auth/kakao'].get.tags[0]").value("인증"))
        .andExpect(jsonPath("$.paths['/api/v1/auth/kakao'].get.responses['302']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/auth/kakao'].get.parameters[*].name",
            containsInAnyOrder("target", "callback")))
        .andExpect(jsonPath("$.paths['/api/v1/auth/google'].get.tags[0]").value("인증"))
        .andExpect(jsonPath("$.paths['/api/v1/auth/google'].get.responses['302']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/auth/google'].get.parameters[*].name",
            containsInAnyOrder("target", "callback")))
        .andExpect(jsonPath("$.paths['/api/v1/auth/refresh'].post.tags[0]").value("인증"))
        .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.responses['204']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/users/me'].get.tags[0]").value("회원"))
        .andExpect(jsonPath("$.paths['/api/v1/admin/auth/refresh'].post.tags[0]").value("운영자"))
        .andExpect(jsonPath("$.paths['/api/v1/admin/auth/logout'].post.tags[0]").value("운영자"))
        .andExpect(jsonPath("$.paths['/api/v1/admin/me'].get.tags[0]").value("운영자"))
        .andExpect(jsonPath("$.paths['/api/v1/admin/me'].get.security[0].bearerAuth").exists());
  }

  @Test
  void swaggerExposesOnlyThePresignedPhotoUploadAndReadPaths() throws Exception {
    String thumbnail = "$.paths['/api/v1/courts/{courtId}/thumbnail/url'].get";
    String profileIssue = "$.paths['/api/v1/users/me/profile-image/uploads'].post.responses";
    String courtIssue = "$.paths['/api/v1/admin/courts/{courtId}/thumbnail/uploads'].post.responses";
    String profileComplete = "$.paths['/api/v1/users/me/profile-image/uploads/{uploadId}/complete'].post.responses";
    String courtComplete = "$.paths['/api/v1/admin/courts/{courtId}/thumbnail/uploads/{uploadId}/complete'].post.responses";
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/courts/{courtId}/thumbnail']").doesNotExist())
        .andExpect(jsonPath("$.paths['/api/v1/users/{userId}/profile-image']").doesNotExist())
        .andExpect(jsonPath("$.paths['/api/v1/users/me/profile-image'].put").doesNotExist())
        .andExpect(jsonPath("$.paths['/api/v1/users/me/profile-image/uploads'].post").exists())
        .andExpect(jsonPath("$.paths['/api/v1/users/{userId}/profile-image/url'].get").exists())
        .andExpect(jsonPath(thumbnail + ".tags[0]").value("코트"))
        .andExpect(jsonPath(thumbnail + ".operationId").value("getCourtThumbnailUrl"))
        .andExpect(jsonPath(thumbnail + ".security[0].bearerAuth").exists())
        .andExpect(jsonPath(thumbnail + ".responses['404'].content['application/json']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/users/{userId}/profile-image/url'].get.responses['404']").exists())
        .andExpect(jsonPath(profileIssue + "['201'].content['application/json']").exists())
        .andExpect(jsonPath(profileIssue + "['200']").doesNotExist())
        .andExpect(jsonPath(profileIssue + "['413'].content['application/json']").exists())
        .andExpect(jsonPath(courtIssue + "['201']").exists())
        .andExpect(jsonPath(courtIssue + "['404']").exists())
        .andExpect(jsonPath(profileComplete + "['409'].content['application/json']").exists())
        .andExpect(jsonPath(profileComplete + "['410']").exists())
        .andExpect(jsonPath(courtComplete + "['409']").exists())
        .andExpect(jsonPath(courtComplete + "['410']").exists())
        .andExpect(jsonPath("$.components.schemas.UserResponse.properties.profileImageUrl.description",
            containsString("/url")))
        .andExpect(jsonPath("$.components.schemas.MatchListItemResponse.properties.courtThumbnailUrl.description",
            containsString("/url")))
        .andExpect(jsonPath("$.components.schemas.ImageUploadRequest.properties.size.maximum").value(5242880))
        .andExpect(jsonPath("$.components.schemas.ImageLinkResponse.properties.expiresAt.format").value("date-time"));
  }

  @Test
  void swaggerDocumentsPhotoDeletionAndOnboardingExample() throws Exception {
    String deletion = "$.paths['/api/v1/users/me/profile-image'].delete.responses";
    String onboarding = "$.paths['/api/v1/users/me/onboarding'].post";
    String jsonBody = onboarding + ".requestBody.content['application/json']";
    String example = jsonBody + ".examples['가입 완료 예시'].value";
    String conflictExamples = onboarding + ".responses['409'].content['application/json'].examples";
    String profile = "$.components.schemas.UserResponse.properties.profile";
    String cityCode = "$.paths['/api/v1/cities/{cityCode}/areas'].get.parameters[0].example";
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(deletion + "['204']").exists())
        .andExpect(jsonPath(deletion + "['204'].content").doesNotExist())
        .andExpect(jsonPath(deletion + "['200']").doesNotExist())
        .andExpect(jsonPath(onboarding + ".responses['400']").exists())
        .andExpect(jsonPath(conflictExamples + "['닉네임 중복'].value.code").value("NICKNAME_CONFLICT"))
        .andExpect(jsonPath(conflictExamples + "['완료 후 다른 내용 제출'].value.code").value("COMMON409"))
        .andExpect(jsonPath(jsonBody + ".schema['$ref']").value("#/components/schemas/OnboardingRequest"))
        .andExpect(jsonPath(example + ".ntrp").value("4.0+"))
        .andExpect(jsonPath(example + ".activityAreaCodes[0]").value("11440"))
        .andExpect(jsonPath(example + ".sameGenderOnly").value(false))
        .andExpect(jsonPath(profile + ".oneOf[0]['$ref']").value("#/components/schemas/UserProfileResponse"))
        .andExpect(jsonPath(profile + ".oneOf[1].type").value("null"))
        .andExpect(jsonPath(cityCode).isString())
        .andExpect(jsonPath(cityCode).value("11"));
  }

  @Test
  void swaggerDocumentsNotifications() throws Exception {
    String list = "$.paths['/api/v1/users/me/notifications'].get";
    String read = "$.paths['/api/v1/notifications/{notificationId}/read'].put";
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(list + ".tags[0]").value("알림"))
        .andExpect(jsonPath(list + ".security[0].bearerAuth").exists())
        .andExpect(jsonPath(list + ".parameters[*].name",
            containsInAnyOrder("category", "unreadOnly", "page", "size")))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'category')].schema.enum[*]",
            containsInAnyOrder("PARTICIPATING", "HOSTING", "RECOMMENDED")))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'unreadOnly')].schema.default").value(false))
        .andExpect(jsonPath(list + ".responses['200'].content['application/json'].examples['알림 목록']").exists())
        .andExpect(jsonPath(list + ".responses['400']").exists())
        .andExpect(jsonPath(list + ".responses['401']").exists())
        .andExpect(jsonPath(read + ".tags[0]").value("알림"))
        .andExpect(jsonPath(read + ".responses['404'].content['application/json'].examples['알림 없음'].value.code")
            .value("NOTIFICATION_NOT_FOUND"));
  }

  @Test
  void swaggerDocumentsRankings() throws Exception {
    String list = "$.paths['/api/v1/rankings'].get";
    String mine = "$.paths['/api/v1/rankings/me'].get";
    String member = "$.paths['/api/v1/rankings/{userId}'].get";
    String previous = "$.paths['/api/v1/rankings/previous'].get";
    String player = "$.components.schemas.RankingPlayerResponse.properties";
    var docs = mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(list + ".parameters[*].name",
            containsInAnyOrder("period", "sort", "page", "size")))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'period')].schema.default").value("MONTH"))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'sort')].schema.enum[*]",
            containsInAnyOrder("POINTS", "MATCHES")))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'size')].schema.maximum").value(50))
        .andExpect(jsonPath(list + ".responses['200'].content['application/json'].examples['순위표'].value.result"
            + ".players.items[1].rank").value(2))
        .andExpect(jsonPath(mine + ".responses['200'].content['application/json'].examples['미참여']").exists())
        .andExpect(jsonPath(member + ".parameters[*].name", containsInAnyOrder("userId", "period")))
        .andExpect(jsonPath(member + ".parameters[?(@.name == 'period')].schema.default").value("MONTH"))
        .andExpect(jsonPath(member + ".responses['200'].content['application/json'].examples['미참여']").exists())
        .andExpect(jsonPath(member + ".responses['404']").exists())
        .andExpect(jsonPath(previous + ".parameters[?(@.name == 'period')].schema.default").value("WEEK"))
        .andExpect(jsonPath(previous + ".responses['200'].content['application/json'].examples['지난 순위 없음']")
            .exists())
        .andExpect(jsonPath(player + ".rankChange.type[*]", containsInAnyOrder("integer", "null")))
        .andExpect(jsonPath(player + ".profileImageUrl.type[*]", containsInAnyOrder("string", "null")));
    for (String operation : new String[] {list, mine, member, previous}) {
      docs.andExpect(jsonPath(operation + ".tags[0]").value("랭킹"))
          .andExpect(jsonPath(operation + ".security[0].bearerAuth").exists())
          .andExpect(jsonPath(operation + ".responses['200'].content['application/json'].schema").exists())
          .andExpect(jsonPath(operation + ".responses['400']").exists())
          .andExpect(jsonPath(operation + ".responses['401']").exists())
          .andExpect(jsonPath(operation + ".responses['403']").exists());
    }
  }

  @Test
  void swaggerDocumentsFavoritePlayers() throws Exception {
    String list = "$.paths['/api/v1/users/me/favorite-players'].get";
    String favorite = "$.paths['/api/v1/users/me/favorite-players/{userId}']";
    String player = "$.components.schemas.FavoritePlayerResponse.properties";
    String json = ".content['application/json']";
    var docs = mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(list + ".parameters[*].name", containsInAnyOrder("page", "size")))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'size')].schema.maximum").value(50))
        .andExpect(jsonPath(list + ".responses['200']" + json + ".schema['$ref']").exists())
        .andExpect(jsonPath(list + ".responses['200']" + json
            + ".examples['관심 플레이어'].value.result.items[0].winStreak").value(4))
        .andExpect(jsonPath(list + ".responses['200']" + json
            + ".examples['관심 플레이어 없음'].value.result.totalElements").value(0))
        .andExpect(jsonPath(favorite + ".put.responses['404']" + json + ".example.code").value("USER_NOT_FOUND"))
        .andExpect(jsonPath(favorite + ".delete.responses['204']").exists())
        .andExpect(jsonPath(favorite + ".delete.responses['200']").doesNotExist())
        .andExpect(jsonPath("$.components.schemas.PublicProfileResponse.properties.favorite.type").value("boolean"));
    for (String property : new String[] {"rank", "rankChange", "winRate"}) {
      docs.andExpect(jsonPath(player + "." + property + ".type[*]", containsInAnyOrder("integer", "null")));
    }
    for (String operation : new String[] {list, favorite + ".put", favorite + ".delete"}) {
      docs.andExpect(jsonPath(operation + ".tags[0]").value("플레이어"))
          .andExpect(jsonPath(operation + ".security[0].bearerAuth").exists())
          .andExpect(jsonPath(operation + ".responses['400']").exists())
          .andExpect(jsonPath(operation + ".responses['401']" + json + ".example.code").value("AUTH401"))
          .andExpect(jsonPath(operation + ".responses['403']" + json + ".example.code").value("COMMON403"));
    }
  }

  @Test
  void swaggerDocumentsMatchResults() throws Exception {
    String find = "$.paths['/api/v1/matches/{matchId}/result'].get";
    String add = "$.paths['/api/v1/matches/{matchId}/result/games'].post";
    String game = "$.paths['/api/v1/matches/{matchId}/result/games/{gameId}']";
    String attendance = "$.paths['/api/v1/matches/{matchId}/result/attendances/{userId}']";
    String report = "$.paths['/api/v1/matches/{matchId}/result/reports'].post";
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(find + ".tags[0]").value("경기 결과"))
        .andExpect(jsonPath(find + ".security[0].bearerAuth").exists())
        .andExpect(jsonPath(find + ".responses['200'].content['application/json'].examples['입력 중'].value.result"
            + ".players[2].outcome").value("NO_SHOW"))
        .andExpect(jsonPath(add + ".responses['201']").exists())
        .andExpect(jsonPath(add + ".responses['200']").doesNotExist())
        .andExpect(jsonPath(game + ".put.parameters[?(@.name == 'version')].required").value(true))
        .andExpect(jsonPath(game + ".delete.parameters[?(@.name == 'version')].required").value(true))
        .andExpect(jsonPath(game + ".put.responses['409'].content['application/json'].examples['먼저 수정됨'].value"
            + ".code").value("GAME_ALREADY_MODIFIED"))
        .andExpect(jsonPath(attendance + ".put.responses['403']").exists())
        .andExpect(jsonPath(attendance + ".delete.responses['403']").exists())
        .andExpect(jsonPath(report + ".responses['201']").exists())
        .andExpect(jsonPath("$.components.schemas.MatchPlayerResultResponse.properties.points.type[*]",
            containsInAnyOrder("integer", "null")))
        .andExpect(jsonPath("$.components.schemas.MatchPlayerResultResponse.properties.outcome.type[*]",
            containsInAnyOrder("string", "null")))
        .andExpect(jsonPath("$.components.schemas.MatchGameRequest.properties.winnerScore.maximum").value(99));
  }

  @Test
  void swaggerDocumentsWebPush() throws Exception {
    String key = "$.paths['/api/v1/web-push/public-key'].get";
    String register = "$.paths['/api/v1/users/me/push-subscriptions'].put";
    String remove = "$.paths['/api/v1/users/me/push-subscriptions/{subscriptionId}'].delete";
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(key + ".tags[0]").value("웹 푸시"))
        .andExpect(jsonPath(key + ".responses['503']").exists())
        .andExpect(jsonPath(register + ".security[0].bearerAuth").exists())
        .andExpect(jsonPath(register + ".responses['200']").exists())
        .andExpect(jsonPath(register + ".responses['400']").exists())
        .andExpect(jsonPath("$.components.schemas.PushSubscriptionRequest.required",
            containsInAnyOrder("endpoint", "keys")))
        .andExpect(jsonPath(remove + ".responses['204']").exists());
  }

  @Test
  void swaggerSeparatesMatchDiscoveryParametersAndResponses() throws Exception {
    String list = "$.paths['/api/v1/matches'].get";
    String detail = "$.paths['/api/v1/matches/{matchId}'].get";
    String listJson = list + ".responses['200'].content['application/json']";
    String detailJson = detail + ".responses['200'].content['application/json']";
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(list + ".tags[0]").value("매치 조회"))
        .andExpect(jsonPath(detail + ".tags[0]").value("매치 조회"))
        .andExpect(jsonPath(list + ".security[0].bearerAuth").exists())
        .andExpect(jsonPath(detail + ".security[0].bearerAuth").exists())
        .andExpect(jsonPath(list + ".parameters[*].name",
            containsInAnyOrder("sort", "dates", "startTimeFrom", "startTimeTo", "matchTypes", "areaCodes",
                "minNtrp", "maxNtrp", "sameGenderOnly", "applicableOnly", "rankedOnly", "page", "size")))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'areaCodes')].schema.maxItems").value(3))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'sort')].schema.default").value("RECOMMENDED"))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'sort')].schema.enum[*]",
            containsInAnyOrder("RECOMMENDED", "EARLIEST")))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'dates')].schema.items.format").value("date"))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'dates')].schema.maxItems").value(14))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'applicableOnly')].schema.default").value(false))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'rankedOnly')].schema.default").value(false))
        .andExpect(jsonPath(list + ".parameters[?(@.name == 'size')].schema.maximum").value(50))
        .andExpect(jsonPath(detail + ".parameters[0].name").value("matchId"))
        .andExpect(jsonPath(detail + ".parameters[0].required").value(true))
        .andExpect(jsonPath(listJson + ".schema['$ref']").isString())
        .andExpect(jsonPath(detailJson + ".schema['$ref']").isString())
        .andExpect(jsonPath(listJson + ".examples['모집 매치 목록'].value.result.items[0].startsAt")
            .value("2026-11-15T05:00:00Z"))
        .andExpect(jsonPath(listJson + ".examples['검색 결과 없음'].value.result.totalElements").value(0))
        .andExpect(jsonPath(detailJson + ".examples['신청 가능'].value.result.canApply").value(true))
        .andExpect(jsonPath(detailJson + ".examples['신청 가능'].value.result.myApplicationStatus").value(nullValue()))
        .andExpect(jsonPath(detailJson + ".examples['신청 가능'].value.result.court.facilities").doesNotExist())
        .andExpect(jsonPath(detailJson + ".examples['신청 가능'].value.result.court.kakaoPlaceId").value("8152837"))
        .andExpect(jsonPath(detailJson + ".examples['신청 가능'].value.result.recruitmentDeadline")
            .value("2026-11-15T03:00:00Z"))
        .andExpect(jsonPath(detailJson + ".examples['확정된 매치'].value.result.matchStatus").value("CONFIRMED"))
        .andExpect(jsonPath(detailJson + ".examples['확정된 매치'].value.result.recruitmentOpen").value(false))
        .andExpect(jsonPath(detailJson + ".examples['확정된 매치'].value.result.applicationBlockReason")
            .value("MATCH_RECRUITMENT_CLOSED"))
        .andExpect(jsonPath(detailJson + ".examples['확정된 매치'].value.result.myApplicationStatus").value("CONFIRMED"))
        .andExpect(jsonPath(detailJson + ".examples['경기가 시작된 매치'].value.result.matchStatus").value("RECRUITING"))
        .andExpect(jsonPath(detailJson + ".examples['경기가 시작된 매치'].value.result.recruitmentOpen").value(false))
        .andExpect(jsonPath(detailJson + ".examples['경기가 시작된 매치'].value.result.applicationBlockReason")
            .value("MATCH_RECRUITMENT_CLOSED"))
        .andExpect(jsonPath(detailJson + ".examples['경기가 시작된 매치'].value.result.myApplicationStatus").value(nullValue()))
        .andExpect(jsonPath("$.components.schemas.MatchListItemResponse.properties.startsAt.format").value("date-time"))
        .andExpect(jsonPath("$.components.schemas.MatchListItemResponse.properties.sameGenderOnly.type").value("boolean"))
        .andExpect(jsonPath("$.components.schemas.MatchListItemResponse.properties.ranked.type").value("boolean"))
        .andExpect(jsonPath("$.components.schemas.MatchListItemResponse.properties.hostGender.enum",
            containsInAnyOrder("MALE", "FEMALE")))
        .andExpect(jsonPath("$.components.schemas.MatchListItemResponse.properties.hostGender.type[*]",
            containsInAnyOrder("string", "null")))
        .andExpect(jsonPath("$.components.schemas.MatchListItemResponse.properties.areaCode.type[*]",
            containsInAnyOrder("string", "null")))
        .andExpect(jsonPath("$.components.schemas.MatchListItemResponse.properties.courtThumbnailUrl.type[*]",
            containsInAnyOrder("string", "null")))
        .andExpect(jsonPath("$.components.schemas.CourtInfo.properties.thumbnailUrl.type[*]",
            containsInAnyOrder("string", "null")))
        .andExpect(jsonPath("$.components.schemas.CourtInfo.properties.facilities").doesNotExist())
        .andExpect(jsonPath("$.components.schemas.CourtInfo.properties.kakaoPlaceId.type[*]",
            containsInAnyOrder("string", "null")))
        .andExpect(jsonPath("$.components.schemas.MatchDetailResponse.properties.sameGenderOnly.type").value("boolean"))
        .andExpect(jsonPath("$.components.schemas.MatchDetailResponse.properties.ranked.type").value("boolean"))
        .andExpect(jsonPath("$.components.schemas.MatchDetailResponse.properties.hostGender.enum",
            containsInAnyOrder("MALE", "FEMALE")))
        .andExpect(jsonPath("$.components.schemas.MatchDetailResponse.properties.hostGender.type[*]",
            containsInAnyOrder("string", "null")))
        .andExpect(jsonPath("$.components.schemas.MatchDetailResponse.properties.applicationBlockReason.type[*]",
            containsInAnyOrder("string", "null")))
        .andExpect(jsonPath("$.components.schemas.MatchDetailResponse.properties.myApplicationStatus.type[*]",
            containsInAnyOrder("string", "null")))
        .andExpect(jsonPath("$.components.schemas.MatchDetailResponse.properties.myApplicationStatus.enum[*]",
            containsInAnyOrder("PENDING", "PAYMENT_PENDING", "PAYMENT_REPORTED", "CONFIRMED", null)))
        .andExpect(jsonPath(list + ".responses['400'].content['application/json']"
            + ".examples['페이지 범위 초과'].value.code").value("MATCH_PAGE_OUT_OF_RANGE"))
        .andExpect(jsonPath(list + ".responses['401'].content['application/json']"
            + ".examples['인증 필요'].value.code").value("AUTH401"))
        .andExpect(jsonPath(detail + ".responses['403'].content['application/json']"
            + ".examples['온보딩 미완료'].value.code").value("MATCH_ONBOARDING_REQUIRED"))
        .andExpect(jsonPath(detail + ".responses['404'].content['application/json']"
            + ".examples['조회 불가'].value.code").value("MATCH_NOT_FOUND"))
        .andExpect(jsonPath(detail + ".responses['503'].content['application/json']"
            + ".examples['세션 저장소 장애'].value.code").value("COMMON503"));
  }

  @Test
  void swaggerGroupsHostApplicationManagementUnderHostPaths() throws Exception {
    String list = "$.paths['/api/v1/host/matches/{matchId}/applications'].get";
    String accept = "$.paths['/api/v1/host/matches/{matchId}/applications/{applicationId}/accept'].post";
    String reject = "$.paths['/api/v1/host/matches/{matchId}/applications/{applicationId}/reject'].post";
    String cancel = "$.paths['/api/v1/host/matches/{matchId}/cancel'].post";
    String extend = "$.paths['/api/v1/host/matches/{matchId}/extend-recruitment'].post";
    String confirm = "$.paths['/api/v1/host/matches/{matchId}/confirm'].post";
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(extend + ".tags[0]").value("호스트 - 매치 관리"))
        .andExpect(jsonPath(confirm + ".tags[0]").value("호스트 - 매치 관리"))
        .andExpect(jsonPath(extend + ".requestBody").doesNotExist())
        .andExpect(jsonPath(confirm + ".requestBody").doesNotExist())
        .andExpect(jsonPath(extend + ".responses['409'].content['application/json']"
            + ".examples['후속 조치 대상 아님'].value.code").value("MATCH_NOT_UNDER_CAPACITY"))
        .andExpect(jsonPath(confirm + ".responses['409'].content['application/json']"
            + ".examples['참가자 없음'].value.code").value("MATCH_NO_PARTICIPANTS"))
        .andExpect(jsonPath(confirm + ".responses['409'].content['application/json']"
            + ".examples['모집 마감'].value.code").value("MATCH_RECRUITMENT_CLOSED"))
        .andExpect(jsonPath(cancel + ".responses['409'].content['application/json']"
            + ".examples['취소할 수 없는 매치'].value.code").value("MATCH_NOT_CANCELABLE"))
        .andExpect(jsonPath(list + ".tags[0]").value("호스트 - 참가 신청자 관리"))
        .andExpect(jsonPath(accept + ".tags[0]").value("호스트 - 참가 신청자 관리"))
        .andExpect(jsonPath(reject + ".tags[0]").value("호스트 - 참가 신청자 관리"))
        .andExpect(jsonPath(cancel + ".tags[0]").value("호스트 - 매치 관리"))
        .andExpect(jsonPath(cancel + ".requestBody.required").value(true))
        .andExpect(jsonPath(cancel + ".responses['400'].content['application/json']"
            + ".examples['직접 입력 누락'].value.code").value("MATCH_CANCEL_DETAIL_REQUIRED"))
        .andExpect(jsonPath(cancel + ".responses['403'].content['application/json']"
            + ".examples['호스트 아님'].value.code").value("MATCH_NOT_HOST"))
        .andExpect(jsonPath(list + ".security[0].bearerAuth").exists())
        .andExpect(jsonPath(list + ".responses['200'].content['application/json']"
            + ".examples['신청 관리 화면'].value.result.match.courtNumber").value("3"))
        .andExpect(jsonPath(list + ".responses['403'].content['application/json']"
            + ".examples['호스트 아님'].value.code").value("NOT_MATCH_HOST"))
        .andExpect(jsonPath(accept + ".responses['409'].content['application/json']"
            + ".examples['성별 잔여석 없음'].value.code").value("SEAT_UNAVAILABLE"))
        .andExpect(jsonPath(reject + ".requestBody").doesNotExist())
        .andExpect(jsonPath(reject + ".responses['400']").doesNotExist())
        .andExpect(jsonPath("$.paths['/api/v1/matches/{matchId}/applications'].get").doesNotExist());
  }

  @Test
  void swaggerDocumentsPaginatedMatchAndApplicationItems() throws Exception {
    var response = mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andReturn().getResponse();
    JsonNode openApi = json.readTree(response.getContentAsString());

    JsonNode matchPage = paginationSchema(openApi, "/api/v1/matches");
    assertThat(matchPage.path("required")).anyMatch(field -> field.asText().equals("totalElements"));
    JsonNode matches = matchPage.path("properties");
    assertThat(matches.propertyNames()).containsExactlyInAnyOrder("items", "page", "size", "hasNext", "totalElements");
    assertThat(matches.at("/items/items/$ref").asText()).isEqualTo("#/components/schemas/MatchListItemResponse");

    for (String path : new String[]{"/api/v1/users/me/applications", "/api/v1/users/me/applications/closed"}) {
      JsonNode applicationPage = paginationSchema(openApi, path);
      assertThat(applicationPage.path("required")).anyMatch(field -> field.asText().equals("totalElements"));
      JsonNode applications = applicationPage.path("properties");
      assertThat(applications.propertyNames())
          .containsExactlyInAnyOrder("items", "page", "size", "hasNext", "totalElements");
      assertThat(applications.at("/items/items/$ref").asText())
          .isEqualTo("#/components/schemas/MyMatchApplicationListItemResponse");
    }
    assertThat(openApi.at("/components/schemas/MyMatchApplicationListItemResponse/properties/ranked/type").asText())
        .isEqualTo("boolean");
  }

  @Test
  void swaggerDocumentsHomeRecommendationsAndSearchThroughSavedRequests() throws Exception {
    String home = "$.paths['/api/v1/matches/recommendations'].get";
    String savedResults = "$.paths['/api/v1/match-requests/{requestId}/results'].get";
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(home + ".security[0].bearerAuth").exists())
        .andExpect(jsonPath("$.paths['/api/v1/matches/search']").doesNotExist())
        .andExpect(jsonPath("$.components.schemas.MatchSearchRequest.required", containsInAnyOrder("dates", "areaCodes",
            "startTimeFrom", "startTimeTo", "matchTypes", "minNtrp", "maxNtrp", "sameGenderOnly")))
        .andExpect(jsonPath(savedResults + ".parameters[*].name",
            containsInAnyOrder("requestId", "exactPage", "similarPage", "size")))
        .andExpect(jsonPath("$.components.schemas.MatchSearchResponse.properties.exactMatches['$ref']").isString())
        .andExpect(jsonPath("$.components.schemas.MatchSearchResponse.properties.similarMatches['$ref']").isString())
        .andExpect(jsonPath(savedResults + ".responses['400'].content['application/json']"
            + ".examples['페이지 범위 초과'].value.code").value("MATCH_PAGE_OUT_OF_RANGE"))
        .andExpect(jsonPath(home + ".responses['200'].content['application/json'].schema['$ref']").isString())
        .andExpect(jsonPath(home + ".responses['400'].content['application/json']"
            + ".examples['페이지 범위 초과'].value.code").value("MATCH_PAGE_OUT_OF_RANGE"))
        .andExpect(jsonPath(home + ".responses['401'].content['application/json']"
            + ".examples['인증 필요'].value.code").value("AUTH401"))
        .andExpect(jsonPath(home + ".responses['403'].content['application/json']"
            + ".examples['온보딩 미완료'].value.code").value("MATCH_ONBOARDING_REQUIRED"))
        .andExpect(jsonPath(home + ".responses['503'].content['application/json']"
            + ".examples['세션 저장소 장애'].value.code").value("COMMON503"));
  }

  @Test
  void swaggerReusesMatchRequestErrorResponsesFromDomainStatuses() throws Exception {
    String collection = "$.paths['/api/v1/match-requests'].post.responses";
    String request = "$.paths['/api/v1/match-requests/{requestId}";
    var docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    docs.andExpect(jsonPath(collection + "['400'].content['application/json']"
            + ".examples['날짜 범위']['$ref']").value("#/components/examples/matchRequestInvalidDate"))
        .andExpect(jsonPath(collection + "['400'].content['application/json']"
            + ".examples['오늘의 지난 시작 시각']['$ref']").value("#/components/examples/matchRequestPastStartTime"))
        .andExpect(jsonPath(collection + "['403'].content['application/json']"
            + ".examples['온보딩 미완료']['$ref']").value("#/components/examples/matchRequestOnboardingRequired"))
        .andExpect(jsonPath(request + "'].delete.responses['403'].content['application/json']"
            + ".examples['온보딩 미완료']['$ref']").value("#/components/examples/matchRequestOnboardingRequired"))
        .andExpect(jsonPath("$.components.examples.matchRequestOnboardingRequired.value.code")
            .value("MATCH_ONBOARDING_REQUIRED"))
        .andExpect(jsonPath("$.components.examples.matchRequestOnboardingRequired.value.message")
            .value("온보딩을 완료해야 매치 요청 기능을 이용할 수 있습니다."))
        .andExpect(jsonPath(collection + "['400'].content['application/json']"
            + ".examples['동성만과 혼합복식']['$ref']").value("#/components/examples/matchRequestInvalidPreferences"))
        .andExpect(jsonPath(collection + "['409'].content['application/json']"
            + ".examples['요청 상한']['$ref']").value("#/components/examples/matchRequestLimitReached"))
        .andExpect(jsonPath(request + "/results'].get.responses['404'].content['application/json']"
            + ".examples['요청 없음']['$ref']").value("#/components/examples/matchRequestNotFound"))
        .andExpect(jsonPath(request + "'].get.responses['404'].content['application/json']"
            + ".examples['요청 없음']['$ref']").value("#/components/examples/matchRequestNotFound"))
        .andExpect(jsonPath(request + "'].delete.responses['404'].content['application/json']"
            + ".examples['요청 없음']['$ref']").value("#/components/examples/matchRequestNotFound"));
    for (var example : Map.of(
        "matchRequestInvalidDate", MatchErrorStatus.MATCH_REQUEST_INVALID_DATE,
        "matchRequestPastStartTime", MatchErrorStatus.MATCH_REQUEST_PAST_START_TIME,
        "matchRequestInvalidPreferences", MatchErrorStatus.MATCH_REQUEST_INVALID_PREFERENCES,
        "matchRequestLimitReached", MatchErrorStatus.MATCH_REQUEST_LIMIT_REACHED,
        "matchRequestNotFound", MatchErrorStatus.MATCH_REQUEST_NOT_FOUND).entrySet()) {
      var reason = example.getValue().getReason();
      String value = "$.components.examples." + example.getKey() + ".value";
      docs.andExpect(jsonPath(value + ".isSuccess").value(false))
          .andExpect(jsonPath(value + ".code").value(reason.getCode()))
          .andExpect(jsonPath(value + ".message").value(reason.getMessage()))
          .andExpect(jsonPath(value + ".result").doesNotExist());
    }
  }

  @Test
  void swaggerDocumentsRecentPlayersAndRecentMatchDate() throws Exception {
    String recent = "$.paths['/api/v1/users/players/recent'].get";
    String recentJson = recent + ".responses['200'].content['application/json']";
    String recentMatchDate = "$.components.schemas.PublicProfileResponse.properties.recentMatchDate";
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(recent + ".tags[0]").value("플레이어"))
        .andExpect(jsonPath(recent + ".security[0].bearerAuth").exists())
        .andExpect(jsonPath(recent + ".parameters").doesNotExist())
        .andExpect(jsonPath(recent + ".responses['403'].content['application/json']").exists())
        .andExpect(jsonPath(recentJson + ".schema['$ref']").exists())
        .andExpect(jsonPath(recentJson + ".examples['최근 함께한 사람'].value.result[0].userId").value(12))
        .andExpect(jsonPath(recentJson + ".examples['함께한 사람 없음'].value.result").isEmpty())
        .andExpect(jsonPath("$.components.schemas.RecentPlayerResponse.properties.proposalAvailable.type")
            .value("boolean"))
        .andExpect(jsonPath(recentMatchDate + ".type[*]", containsInAnyOrder("string", "null")))
        .andExpect(jsonPath(recentMatchDate + ".format").value("date"));
  }

  @Test
  void swaggerDocumentsTheRankBadgeAndHeadToHeadOnProfiles() throws Exception {
    String profile = "$.components.schemas.PublicProfileResponse.properties";
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/users/{userId}/profile'].get.responses['400']").exists())
        .andExpect(jsonPath(profile + ".rankBadge.type[*]", containsInAnyOrder("object", "null")))
        .andExpect(jsonPath(profile + ".headToHead.type[*]", containsInAnyOrder("object", "null")))
        .andExpect(jsonPath("$.components.schemas.RankBadgeResponse.properties.month.type").value("string"))
        .andExpect(jsonPath("$.components.schemas.RankBadgeResponse.properties.month.example").value("2026-12"))
        .andExpect(jsonPath("$.components.schemas.HeadToHeadResponse.properties[*]", hasSize(3)));
  }

  @Test
  void swaggerDocumentsHomeFilterSettings() throws Exception {
    String favorites = "$.paths['/api/v1/users/me/favorite-areas']";
    String favorite = "$.paths['/api/v1/users/me/favorite-areas/{areaCode}']";
    String times = "$.paths['/api/v1/users/me/saved-times']";
    String time = "$.paths['/api/v1/users/me/saved-times/{savedTimeId}']";
    String conditions = "$.paths['/api/v1/users/me/recent-conditions']";
    String json = ".content['application/json']";
    String request = "$.components.schemas.SavedTimeRequest";
    mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(favorites + ".get.tags[0]").value("홈 필터"))
        .andExpect(jsonPath(favorites + ".get.security[0].bearerAuth").exists())
        .andExpect(jsonPath(favorites + ".get.parameters").doesNotExist())
        .andExpect(jsonPath(favorites + ".get.responses['200']" + json
            + ".examples['즐겨찾기 지역'].value.result[0].code").value("11410"))
        .andExpect(jsonPath(favorite + ".put.requestBody").doesNotExist())
        .andExpect(jsonPath(favorite + ".put.parameters[*].name", containsInAnyOrder("areaCode")))
        .andExpect(jsonPath(favorite + ".put.responses['200']").exists())
        .andExpect(jsonPath(favorite + ".put.responses['400']" + json).exists())
        .andExpect(jsonPath(favorite + ".delete.responses['204']").exists())
        .andExpect(jsonPath(favorite + ".delete.responses['204'].content").doesNotExist())
        .andExpect(jsonPath(favorite + ".delete.responses['200']").doesNotExist())
        .andExpect(jsonPath(times + ".get.responses['200']" + json
            + ".examples['저장한 시간'].value.result[1].endTime").value("24:00"))
        .andExpect(jsonPath(times + ".get.responses['403']" + json).exists())
        .andExpect(jsonPath(times + ".post.responses['201']").exists())
        .andExpect(jsonPath(times + ".post.responses['200']").doesNotExist())
        .andExpect(jsonPath(times + ".post.responses['409']" + json
            + ".examples['이미 저장한 시간'].value.code").value("SAVED_TIME_DUPLICATED"))
        .andExpect(jsonPath(times + ".post.responses['409']" + json
            + ".examples['개수 제한'].value.code").value("SAVED_TIME_LIMIT_REACHED"))
        .andExpect(jsonPath(time + ".delete.responses['400']" + json).exists())
        .andExpect(jsonPath(request + ".required", containsInAnyOrder("startTime", "endTime")))
        .andExpect(jsonPath(request + ".properties.length()").value(2))
        .andExpect(jsonPath(conditions + ".get.responses['200']" + json
            + ".examples['저장한 적 없음'].value.result.matchTypes").isEmpty())
        .andExpect(jsonPath(conditions + ".put.responses['200']").exists())
        .andExpect(jsonPath(conditions + ".put.responses['400']" + json
            + ".examples['동성만과 혼합복식'].value.code").value("COMMON400"))
        .andExpect(jsonPath("$.components.schemas.RecentConditionsRequest.required").doesNotExist())
        .andExpect(jsonPath("$.components.schemas.RecentConditionsRequest.properties.matchTypes.items.enum",
            containsInAnyOrder("SINGLES", "RALLY", "DOUBLES", "MIXED_DOUBLES")))
        .andExpect(jsonPath(time + ".delete.responses['204'].content").doesNotExist())
        .andExpect(jsonPath(time + ".delete.responses['404']" + json + ".example.code")
            .value("SAVED_TIME_NOT_FOUND"));
  }

  @Test
  void swaggerDocumentsHostedMatchLists() throws Exception {
    String mine = "$.paths['/api/v1/host/matches'].get";
    String hosted = "$.paths['/api/v1/users/{userId}/hosted-matches'].get";
    var docs = mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(mine + ".tags[0]").value("호스트 - 매치 관리"))
        .andExpect(jsonPath(mine + ".security[0].bearerAuth").exists())
        .andExpect(jsonPath(mine + ".parameters[*].name",
            containsInAnyOrder("statuses", "recipientUserId", "page", "size")))
        .andExpect(jsonPath(mine + ".parameters[?(@.name == 'recipientUserId')].required").value(false))
        .andExpect(jsonPath(mine + ".parameters[?(@.name == 'statuses')].required").value(false))
        .andExpect(jsonPath(mine + ".parameters[?(@.name == 'statuses')].schema.items.enum[*]",
            containsInAnyOrder("RECRUITING", "CONFIRMED")))
        .andExpect(jsonPath(mine + ".parameters[?(@.name == 'size')].schema.maximum").value(50))
        .andExpect(jsonPath(mine + ".responses['200'].content['application/json']"
            + ".examples['제안할 매치 고르기'].value.result.items[0].currentParticipantCount").value(2))
        .andExpect(jsonPath(mine + ".responses['200'].content['application/json']"
            + ".examples['매치 현황'].value.result.items[*].matchStatus",
            containsInAnyOrder("RECRUITING", "CONFIRMED")))
        .andExpect(jsonPath(mine + ".responses['200'].content['application/json']"
            + ".examples['제안받을 회원을 보낸 경우'].value.result.items[1].proposalBlockReason")
            .value("PROPOSAL_DUPLICATED"))
        .andExpect(jsonPath(mine + ".responses['400'].content['application/json']"
            + ".examples['조회할 수 없는 상태'].value.code").value("COMMON400"))
        .andExpect(jsonPath(mine + ".responses['403'].content['application/json']"
            + ".examples['온보딩 미완료'].value.code").value("MATCH_ONBOARDING_REQUIRED"))
        .andExpect(jsonPath(mine + ".responses['404'].content['application/json']"
            + ".examples['회원 없음'].value.code").value("USER_NOT_FOUND"))
        .andExpect(jsonPath(mine + ".responses['400'].content['application/json']"
            + ".examples['페이지 범위 초과'].value.code").value("MATCH_PAGE_OUT_OF_RANGE"))
        .andExpect(jsonPath(hosted + ".tags[0]").value("플레이어"))
        .andExpect(jsonPath(hosted + ".security[0].bearerAuth").exists())
        .andExpect(jsonPath(hosted + ".parameters[*].name", containsInAnyOrder("userId", "page", "size")))
        .andExpect(jsonPath(hosted + ".responses['400'].content['application/json']").exists())
        .andExpect(jsonPath(hosted + ".responses['403'].content['application/json']").exists())
        .andExpect(jsonPath(hosted + ".responses['404'].content['application/json']").exists())
        .andReturn().getResponse();
    JsonNode openApi = json.readTree(docs.getContentAsString());

    assertThat(paginationSchema(openApi, "/api/v1/users/{userId}/hosted-matches")
        .at("/properties/items/items/$ref").asText()).isEqualTo("#/components/schemas/MatchListItemResponse");
    assertThat(paginationSchema(openApi, "/api/v1/host/matches")
        .at("/properties/items/items/$ref").asText()).isEqualTo("#/components/schemas/HostMatchListItemResponse");
    JsonNode item = openApi.at("/components/schemas/MatchListItemResponse/properties");
    JsonNode hostItem = openApi.at("/components/schemas/HostMatchListItemResponse/properties");
    List<String> hostItemFields = new ArrayList<>(item.propertyNames());
    hostItemFields.add("proposalBlockReason");
    assertThat(item.propertyNames()).doesNotContain("proposalBlockReason");
    assertThat(hostItem.propertyNames()).containsExactlyInAnyOrderElementsOf(hostItemFields);
    assertThat(hostItem.at("/proposalBlockReason/type")).extracting(JsonNode::asText)
        .containsExactlyInAnyOrder("string", "null");
  }

  @Test
  void swaggerDocumentsProposals() throws Exception {
    String json = ".content['application/json']";
    String propose = "$.paths['/api/v1/proposals'].post";
    String accept = "$.paths['/api/v1/proposals/{proposalId}/accept'].post";
    String reject = "$.paths['/api/v1/proposals/{proposalId}/reject'].post";
    String undo = "$.paths['/api/v1/proposals/{proposalId}/cancel-rejection'].post";
    String received = "$.paths['/api/v1/users/me/proposals/received'].get";
    String sent = "$.paths['/api/v1/users/me/proposals/sent'].get";
    var docs = mvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(propose + ".tags[0]").value("경기 제안"))
        .andExpect(jsonPath(propose + ".security[0].bearerAuth").exists())
        .andExpect(jsonPath(propose + ".responses['201']" + json
            + ".examples['응답 대기'].value.result.proposalStatus").value("PENDING"))
        .andExpect(jsonPath(propose + ".responses['400']" + json
            + ".examples['매치 선택 오류'].value.code").value("PROPOSAL_MATCH_REQUIRED"))
        .andExpect(jsonPath(propose + ".responses['401']" + json).exists())
        .andExpect(jsonPath(propose + ".responses['403']" + json).exists())
        .andExpect(jsonPath(propose + ".responses['404']" + json).exists())
        .andExpect(jsonPath(propose + ".responses['409']" + json
            + ".examples['이미 제안한 회원'].value.code").value("PROPOSAL_DUPLICATED"))
        .andExpect(jsonPath("$.components.schemas.MatchProposalCreateRequest.required",
            containsInAnyOrder("recipientUserId")))
        .andExpect(jsonPath("$.components.schemas.MatchProposalCreateRequest.properties.message.maxLength").value(100))
        .andExpect(jsonPath(accept + ".responses['200']" + json
            + ".examples['수락'].value.result.applicationStatus").value("PAYMENT_PENDING"))
        .andExpect(jsonPath(accept + ".responses['404']" + json).exists())
        .andExpect(jsonPath(accept + ".responses['409']" + json + ".examples[*].value.code",
            containsInAnyOrder("PROPOSAL_NOT_PENDING", "MATCH_CANCELED", "MATCH_NOT_RECRUITING", "PROPOSAL_EXPIRED",
                "MATCH_RECRUITMENT_CLOSED", "RECRUITMENT_FULL", "APPLICATION_DUPLICATED", "APPLICATION_REJECTED")))
        .andExpect(jsonPath(reject + ".responses['200']" + json
            + ".examples['거절'].value.result.proposalStatus").value("REJECTED"))
        .andExpect(jsonPath(reject + ".responses['401']" + json).exists())
        .andExpect(jsonPath(reject + ".responses['404']" + json).exists())
        .andExpect(jsonPath(reject + ".responses['409']" + json
            + ".examples['만료'].value.code").value("PROPOSAL_EXPIRED"))
        .andExpect(jsonPath(undo + ".responses['200']" + json
            + ".examples['거절 되돌리기'].value.result.proposalStatus").value("PENDING"))
        .andExpect(jsonPath(undo + ".responses['409']" + json
            + ".examples['모집 중 아님'].value.code").value("MATCH_NOT_RECRUITING"))
        .andExpect(jsonPath(received + ".parameters[*].name", containsInAnyOrder("page", "size")))
        .andExpect(jsonPath(received + ".responses['200']" + json
            + ".examples['받은 제안'].value.result.items[0].proposer.nickname").exists())
        .andExpect(jsonPath(received + ".responses['400']" + json).exists())
        .andExpect(jsonPath(sent + ".parameters[?(@.name == 'size')].schema.maximum").value(50))
        .andExpect(jsonPath(sent + ".responses['200']" + json
            + ".examples['보낸 제안'].value.result.items[0].recipient.nickname").exists())
        .andReturn().getResponse();
    JsonNode openApi = this.json.readTree(docs.getContentAsString());

    assertThat(paginationSchema(openApi, "/api/v1/users/me/proposals/received")
        .at("/properties/items/items/$ref").asText()).isEqualTo("#/components/schemas/ReceivedProposalResponse");
    assertThat(paginationSchema(openApi, "/api/v1/users/me/proposals/sent")
        .at("/properties/items/items/$ref").asText()).isEqualTo("#/components/schemas/SentProposalResponse");
  }

  private JsonNode paginationSchema(JsonNode openApi, String path) {
    JsonNode content = openApi.path("paths").path(path).at("/get/responses/200/content");
    JsonNode jsonContent = content.path("application/json");
    String envelopeRef = (jsonContent.isMissingNode() ? content.path("*/*") : jsonContent)
        .at("/schema/$ref").asText();
    assertThat(envelopeRef).as("%s response content: %s", path, content).startsWith("#/");
    String resultRef = openApi.at(envelopeRef.substring(1)).at("/properties/result/$ref").asText();
    return openApi.at(resultRef.substring(1));
  }
}
