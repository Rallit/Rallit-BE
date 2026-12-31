package com.rallit.domain.user.controller.swagger;

import com.rallit.domain.ranking.dto.FavoritePlayerResponse;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "플레이어")
@SecurityRequirement(name = "bearerAuth")
@io.swagger.v3.oas.annotations.responses.ApiResponse(
    responseCode = "401", description = "서비스 Bearer 토큰 누락, 만료 또는 인증 실패",
    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
        schema = @Schema(implementation = ApiResponse.class),
        examples = @ExampleObject(value = """
            {
              "isSuccess": false,
              "code": "AUTH401",
              "message": "인증이 필요합니다."
            }
            """)))
@io.swagger.v3.oas.annotations.responses.ApiResponse(
    responseCode = "403", description = "온보딩을 완료하지 않은 회원",
    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
        schema = @Schema(implementation = ApiResponse.class),
        examples = @ExampleObject(value = UserSwagger.ONBOARDING_REQUIRED_EXAMPLE)))
public interface FavoritePlayerSwagger {

  @Operation(
      summary = "관심 플레이어 목록 조회",
      description = """
          플레이어 랭킹(PLY-05-01) 위쪽의 관심 플레이어와 전체보기에서 씁니다. 내가 등록한 회원만 나옵니다.

          - 모두 이번 달 포인트순 기준입니다. 순위, 변동, 포인트는 `GET /api/v1/rankings?period=MONTH`의 순위표와 같은 값이고, 승률은 `GET /api/v1/rankings/me`의 `winRate`와 같은 방법으로 계산합니다.
          - 순위표의 순서로 나옵니다. 이번 달 순위가 없는 회원은 그 뒤에 최근에 등록한 순으로 나옵니다.
          - 위쪽 카드의 한 줄은 다음 순서로 고르는 것을 추천합니다.
            1. `winStreak`이 2 이상이면 "4연승"
            2. `rankChange`가 양수면 "▲1", 음수면 "▼1"
            3. `rank`가 있으면 "15위"
            4. 모두 아니면 순위 없음 표시
          - 전체보기의 인원수는 `totalElements`입니다. 0이면 관심 플레이어 추가하기(PLY-05-04)를 보여 줍니다.
          - 탈퇴한 회원은 목록과 인원수에서 빠집니다.
          - 등록하거나 해제하면 순서와 페이지가 밀리므로 첫 페이지부터 다시 부릅니다.
          - 목록의 범위를 벗어난 `page`는 빈 `items`를 반환합니다. `page`는 10000까지 보낼 수 있고 그보다 크면 400입니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "조회 성공", useReturnTypeSchema = true,
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, examples = {
          @ExampleObject(name = "관심 플레이어", value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다.",
                "result": {
                  "items": [
                    {"userId": 12, "nickname": "하린", "profileImageUrl": "/api/v1/users/12/profile-image", "rank": 1, "rankChange": 1, "points": 17, "winRate": 80, "winStreak": 4},
                    {"userId": 7, "nickname": "도윤", "profileImageUrl": null, "rank": 2, "rankChange": -1, "points": 12, "winRate": 100, "winStreak": 3},
                    {"userId": 5, "nickname": "지호", "profileImageUrl": null, "rank": 11, "rankChange": 0, "points": 11, "winRate": 67, "winStreak": 0},
                    {"userId": 27, "nickname": "은수", "profileImageUrl": null, "rank": null, "rankChange": null, "points": 0, "winRate": null, "winStreak": 0}
                  ],
                  "page": 0,
                  "size": 20,
                  "hasNext": false,
                  "totalElements": 4
                }
              }
              """),
          @ExampleObject(name = "관심 플레이어 없음", value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다.",
                "result": {"items": [], "page": 0, "size": 20, "hasNext": false, "totalElements": 0}
              }
              """)
      }))
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "400", description = "`page`, `size` 값 오류",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class)))
  ResponseEntity<ApiResponse<PageResponse<FavoritePlayerResponse>>> list(
      @Parameter(hidden = true) UserDetails principal,
      @Parameter(description = "0부터 시작하는 페이지")
      @Min(0) @Max(10000) int page,
      @Parameter(description = "페이지당 요청할 최대 항목 수")
      @Min(1) @Max(50) int size);

  @Operation(
      summary = "관심 플레이어 등록",
      description = """
          - 상대 프로필(MY-01-08)의 하트를 켤 때 씁니다. 요청 본문은 없습니다.
          - 이미 등록한 회원을 다시 보내도 200이며 한 번만 저장합니다.
          - 등록과 해제를 동시에 보내면 어느 쪽이 남을지 정해지지 않습니다. 하트를 연달아 누르면 앞 요청의 응답을 받은 뒤 다음 요청을 보냅니다.
          - 제안을 받지 않는 회원도 등록할 수 있습니다. 등록한 수에는 제한이 없고, 상대에게 알리지 않습니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "등록 완료 또는 이미 등록한 회원",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다."
              }
              """)))
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "400", description = "본인이거나 회원 ID가 숫자가 아닙니다.",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(name = "본인", value = """
              {
                "isSuccess": false,
                "code": "COMMON400",
                "message": "본인은 관심 플레이어로 등록할 수 없습니다."
              }
              """)))
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "404", description = "없거나 탈퇴했거나 온보딩을 마치지 않은 회원",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(value = PlayerSwagger.USER_NOT_FOUND_EXAMPLE)))
  ResponseEntity<ApiResponse<Void>> add(
      @Parameter(hidden = true) UserDetails principal,
      @Parameter(description = "등록할 회원 ID", example = "12") Long userId);

  @Operation(
      summary = "관심 플레이어 해제",
      description = """
          - 상대 프로필(MY-01-08)의 하트를 끌 때 씁니다.
          - 등록하지 않은 회원, 없거나 탈퇴한 회원을 보내도 204입니다.
          - 등록 요청의 응답을 받기 전에 보내면 등록이 남을 수 있습니다. 앞 요청의 응답을 받은 뒤 보냅니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "204", description = "해제 완료 또는 등록하지 않은 회원")
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "400", description = "회원 ID가 숫자가 아닙니다.",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class)))
  ResponseEntity<Void> remove(
      @Parameter(hidden = true) UserDetails principal,
      @Parameter(description = "해제할 회원 ID", example = "12") Long userId);
}
