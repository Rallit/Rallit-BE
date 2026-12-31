package com.rallit.domain.user.controller.swagger;

import com.rallit.domain.match.dto.response.MatchListItemResponse;
import com.rallit.domain.user.dto.PlayerResponse;
import com.rallit.domain.user.dto.PublicProfileResponse;
import com.rallit.domain.user.dto.RecentPlayerResponse;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.security.authentication.UserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "플레이어")
@SecurityRequirement(name = "bearerAuth")
public interface PlayerSwagger {

  String USER_NOT_FOUND_EXAMPLE = """
      {
        "isSuccess": false,
        "code": "USER_NOT_FOUND",
        "message": "회원을 찾을 수 없습니다."
      }
      """;

  @Operation(
      summary = "플레이어 찾기 목록",
      description = """
          - 경기 제안을 받을 수 있는 회원을 최근 가입 순으로 조회합니다. 제안 받기를 켰고 선호 시간대와 선호 경기 방식을 모두 입력한 회원만 나옵니다.
          - 나 자신과 탈퇴한 회원은 나오지 않습니다. 조회하는 회원은 선호 조건을 입력하지 않았어도 조회할 수 있습니다.
          - 필터는 모두 선택값이며 함께 보내면 모든 조건을 만족하는 회원만 반환합니다.
          - `minNtrp`, `maxNtrp`는 1.0~4.0을 0.5 단위로 보냅니다. 둘 다 생략할 수 있고, 하나만 보내거나 함께 보낼 수 있습니다. 경계를 포함합니다. `4.0+`는 숫자 4.0으로 보냅니다.
          - `areaCodes`는 회원의 활동 지역 중 하나 이상이, `timeSlots`는 선호 시간대 중 하나 이상이 일치하면 포함합니다.
          - 목록의 범위를 벗어난 `page`는 빈 `items`를 반환합니다. `page`는 10000까지 보낼 수 있고 그보다 크면 400입니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "400", description = "NTRP 범위, 자치구 코드, 시간대, 페이지 값 오류",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class)))
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "403", description = "온보딩을 완료하지 않은 회원",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(value = UserSwagger.ONBOARDING_REQUIRED_EXAMPLE)))
  ResponseEntity<ApiResponse<PageResponse<PlayerResponse>>> list(
      @Parameter(hidden = true) UserDetails principal,
      @Parameter(description = "NTRP 최솟값(경계 포함)",
          schema = @Schema(type = "number", example = "2.5"))
      BigDecimal minNtrp,
      @Parameter(description = "NTRP 최댓값(경계 포함). 4.0+는 4.0",
          schema = @Schema(type = "number", example = "3.5"))
      BigDecimal maxNtrp,
      @Parameter(description = "자치구 코드. `areaCodes=11440&areaCodes=11410` 또는 "
          + "`areaCodes=11440,11410`으로 전달할 수 있습니다.")
      @Size(max = 25) List<@NotNull String> areaCodes,
      @Parameter(description = "선호 시간대. 여러 개를 보낼 수 있습니다.")
      List<@NotNull PreferredTimeSlot> timeSlots,
      @Parameter(description = "0부터 시작하는 페이지")
      @Min(0) @Max(10000) int page,
      @Parameter(description = "페이지당 요청할 최대 항목 수")
      @Min(1) @Max(50) int size);

  @Operation(
      summary = "최근 함께한 사람 목록",
      description = """
          - 내가 최근 진행한 매치 3개를 함께한 회원을 조회합니다. 페이지를 나누지 않고 모두 반환하며, 없으면 빈 목록입니다.
          - 진행한 매치는 취소되지 않았고 종료 시각이 지났으며, 호스트가 아닌 참가 확정자가 한 명 이상 있는 매치입니다. 내가 호스트였던 매치와 참가 확정된 매치를 모두 셉니다.
          - 매치의 호스트와 참가 확정자를 반환합니다. 나 자신과 탈퇴한 회원은 나오지 않고, 여러 매치를 함께한 회원은 한 번만 나옵니다.
          - 매치 3개를 먼저 고른 뒤 회원을 거릅니다. 탈퇴한 회원이 있어도 더 오래된 매치로 채우지 않습니다.
          - 가장 최근에 함께한 매치 순이며, 같은 매치에서는 호스트가 먼저 나오고 나머지는 회원 ID가 작은 순입니다.
          - 제안을 받을 수 없는 회원도 나오며 `proposalAvailable`로 구분합니다. 기준은 공개 프로필의 `proposalAvailable`과 같습니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "조회 성공", useReturnTypeSchema = true,
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, examples = {
          @ExampleObject(name = "최근 함께한 사람", value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다.",
                "result": [
                  {
                    "userId": 12,
                    "nickname": "주말랠리",
                    "profileImageUrl": "/api/v1/users/12/profile-image",
                    "experienceYears": 3,
                    "ntrp": "3.0",
                    "activityAreas": [{"code": "11440", "name": "마포구"}],
                    "preferredTimeSlots": ["WEEKEND_MORNING"],
                    "proposalAvailable": true
                  },
                  {
                    "userId": 27,
                    "nickname": "백핸드연습",
                    "profileImageUrl": null,
                    "experienceYears": 0,
                    "ntrp": "1.5",
                    "activityAreas": [],
                    "preferredTimeSlots": [],
                    "proposalAvailable": false
                  }
                ]
              }
              """),
          @ExampleObject(name = "함께한 사람 없음", value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다.",
                "result": []
              }
              """)
      }))
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "403", description = "온보딩을 완료하지 않은 회원",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(value = UserSwagger.ONBOARDING_REQUIRED_EXAMPLE)))
  ResponseEntity<ApiResponse<List<RecentPlayerResponse>>> recent(
      @Parameter(hidden = true) UserDetails principal);

  @Operation(
      summary = "다른 회원의 공개 프로필 조회",
      description = """
          - 온보딩을 완료한 회원의 기본 정보와 선호 경기 조건을 조회합니다. 내 프로필도 같은 형식으로 조회할 수 있습니다.
          - 제안을 받을 수 없는 회원도 조회할 수 있으며 `result.proposalAvailable`로 구분합니다. 제안 받기를 켰고 선호 시간대와 선호 경기 방식을 모두 입력한 회원만 `true`이며, 플레이어 찾기 목록에 나오는 조건과 같습니다.
          - 내 프로필을 조회해도 같은 기준으로 계산하므로 `true`일 수 있습니다. 목록에는 나 자신이 나오지 않으니, 본인 여부는 `result.userId`로 구분합니다.
          - `result.recentMatchDate`는 이 회원이 호스트이거나 참가 확정된 매치 중 가장 최근에 진행한 매치의 시작일(서울 기준)입니다. 진행한 매치의 기준은 최근 함께한 사람 목록과 같고, 없으면 null입니다.
          - `result.favorite`은 닉네임 옆 하트(MY-01-08)에 씁니다. 내가 이 회원을 관심 플레이어로 등록했으면 `true`이고, 이 회원이 나를 등록했는지는 알려 주지 않습니다.
          - `result.rankBadge`는 닉네임 옆 배지("12월 3위")에 쓰는 지난달 순위입니다. 경기한 날이 아니라 결과가 확정된 때(경기 종료 72시간 뒤)가 속한 달로 나누고, 매달 1일 0시(서울)에 바뀝니다. 지난달 순위가 없으면 null입니다. 지난달 결과가 신고로 무효가 되거나 다른 회원이 탈퇴하면 순위도 바뀔 수 있습니다.
          - `result.headToHead`는 나와 이 회원이 상대 팀으로 겨룬 매치의 전적이며, 내가 이긴 매치가 `myWins`입니다. 랭킹 매치가 아니어도 세고 기간을 나누지 않습니다. 매치마다 상대 팀으로 만난 게임만 모아 승, 무, 패를 한 번 셉니다. 확정되지 않았거나 무효가 된 매치는 세지 않습니다. 겨룬 매치가 없거나 내 프로필이면 null입니다.
          - 이번 달과 이번 주 순위는 회원 순위 조회(`GET /api/v1/rankings/{userId}`)로 따로 조회합니다.
          - 이메일, 테니스 시작 연월, 동성만 매칭 설정은 응답에 넣지 않습니다.
          - 탈퇴했거나 온보딩을 마치지 않았거나 없는 회원은 404입니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "400", description = "`userId` 값 오류",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class)))
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "403", description = "온보딩을 완료하지 않은 회원",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(value = UserSwagger.ONBOARDING_REQUIRED_EXAMPLE)))
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "404", description = "조회할 수 없는 회원",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(value = USER_NOT_FOUND_EXAMPLE)))
  ResponseEntity<ApiResponse<PublicProfileResponse>> profile(
      @Parameter(hidden = true) UserDetails principal,
      @Parameter(description = "조회할 회원 ID", example = "1") Long userId);

  @Operation(
      summary = "다른 회원의 호스팅 매치 목록",
      description = """
          - 공개 프로필(MY-01-06)의 호스팅 매치에 씁니다. 카드 한 장만 보여 줄 때는 `size=1`로 조회하고, 전체 건수는 `result.totalElements`로 확인합니다.
          - 이 회원이 연 매치 중 모집 중이고 모집 마감과 최종 마감(경기 시작 1시간 전)이 모두 지나지 않은 매치만 나옵니다. 없으면 빈 목록입니다.
          - 경기 시작 시각이 빠른 순이고, 같으면 매치 ID가 작은 순입니다. 항목은 홈의 매치 목록과 같은 형식입니다.
          - 첫 페이지 이후 결과 범위를 벗어난 `page`는 400입니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "400", description = "페이지 값이 올바르지 않거나 결과 범위를 벗어났습니다.",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(name = "페이지 범위 초과", value = """
              {
                "isSuccess": false,
                "code": "MATCH_PAGE_OUT_OF_RANGE",
                "message": "요청한 페이지가 매치 목록의 범위를 벗어났습니다."
              }
              """)))
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "403", description = "온보딩을 완료하지 않은 회원",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(value = UserSwagger.ONBOARDING_REQUIRED_EXAMPLE)))
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "404", description = "조회할 수 없는 회원",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(value = USER_NOT_FOUND_EXAMPLE)))
  ResponseEntity<ApiResponse<PageResponse<MatchListItemResponse>>> hostedMatches(
      @Parameter(hidden = true) UserDetails principal,
      @Parameter(description = "조회할 회원 ID", example = "1") Long userId,
      @Parameter(description = "0부터 시작하는 페이지")
      @Min(0) @Max(10000) int page,
      @Parameter(description = "페이지당 요청할 최대 항목 수")
      @Min(1) @Max(50) int size);
}
