package com.rallit.domain.user.controller.swagger;

import com.rallit.domain.region.dto.RegionResponse;
import com.rallit.domain.user.dto.RecentConditionsRequest;
import com.rallit.domain.user.dto.RecentConditionsResponse;
import com.rallit.domain.user.dto.SavedTimeRequest;
import com.rallit.domain.user.dto.SavedTimeResponse;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.security.authentication.UserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "홈 필터")
@SecurityRequirement(name = "bearerAuth")
@io.swagger.v3.oas.annotations.responses.ApiResponse(
    responseCode = "403", description = "온보딩을 완료하지 않은 회원",
    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
        schema = @Schema(implementation = ApiResponse.class),
        examples = @ExampleObject(value = UserSwagger.ONBOARDING_REQUIRED_EXAMPLE)))
public interface HomeFilterSwagger {

  @Operation(
      summary = "즐겨찾기 지역 목록 조회",
      description = """
          - 홈 필터의 즐겨찾기 탭에 표시할 자치구를 자치구 코드 순으로 반환합니다. 없으면 빈 목록입니다.
          - 프로필의 활동 지역(`activityAreaCodes`)과 따로 저장합니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "조회 성공", useReturnTypeSchema = true,
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, examples = {
          @ExampleObject(name = "즐겨찾기 지역", value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다.",
                "result": [
                  {"code": "11410", "name": "서대문구"},
                  {"code": "11440", "name": "마포구"}
                ]
              }
              """),
          @ExampleObject(name = "등록된 지역 없음", value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다.",
                "result": []
              }
              """)
      }))
  ResponseEntity<ApiResponse<List<RegionResponse>>> getFavoriteAreas(
      @Parameter(hidden = true) UserDetails principal);

  @Operation(
      summary = "즐겨찾기 지역 추가",
      description = """
          - 자치구 하나를 즐겨찾기에 추가하고 추가한 자치구를 반환합니다. 요청 본문은 없습니다.
          - 이미 추가한 자치구를 다시 보내도 200이며 중복으로 저장하지 않습니다.
          - 즐겨찾기 개수에는 제한이 없습니다. 매치 목록 필터의 `areaCodes`는 최대 3개입니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "추가 완료 또는 이미 추가한 지역", useReturnTypeSchema = true)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "400", description = "등록되지 않은 자치구 코드",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(value = """
              {
                "isSuccess": false,
                "code": "COMMON400",
                "message": "즐겨찾기할 지역을 확인해 주세요."
              }
              """)))
  ResponseEntity<ApiResponse<RegionResponse>> addFavoriteArea(
      @Parameter(hidden = true) UserDetails principal,
      @Parameter(description = "자치구 코드", example = "\"11440\"") String areaCode);

  @Operation(
      summary = "즐겨찾기 지역 삭제",
      description = "자치구 하나를 즐겨찾기에서 뺍니다. 즐겨찾기에 없는 자치구를 보내도 204입니다.")
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "204", description = "삭제 완료 또는 삭제할 지역 없음", content = @Content)
  ResponseEntity<Void> removeFavoriteArea(
      @Parameter(hidden = true) UserDetails principal,
      @Parameter(description = "자치구 코드", example = "\"11440\"") String areaCode);

  @Operation(
      summary = "자주 쓰는 시간 목록 조회",
      description = """
          - 저장한 시간을 저장한 순서로 반환합니다. 최대 4개이며 없으면 빈 목록입니다.
          - `startTime`과 `endTime`은 매치 목록 필터의 `startTimeFrom`, `startTimeTo`에 그대로 넣을 수 있습니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "조회 성공", useReturnTypeSchema = true,
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, examples = {
          @ExampleObject(name = "저장한 시간", value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다.",
                "result": [
                  {"id": 7, "startTime": "16:00", "endTime": "19:00"},
                  {"id": 9, "startTime": "20:00", "endTime": "24:00"}
                ]
              }
              """),
          @ExampleObject(name = "저장한 시간 없음", value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다.",
                "result": []
              }
              """)
      }))
  ResponseEntity<ApiResponse<List<SavedTimeResponse>>> getSavedTimes(
      @Parameter(hidden = true) UserDetails principal);

  @Operation(
      summary = "자주 쓰는 시간 저장",
      description = """
          - 시간 하나를 저장하고 저장한 항목을 반환합니다. 회원당 최대 4개입니다.
          - 정시만 보낼 수 있고 시작 시각은 종료 시각보다 빨라야 합니다. 종료 시각은 `24:00`까지 받습니다.
          - 이미 4개를 저장한 회원이 같은 시간을 다시 보내면 `SAVED_TIME_DUPLICATED`로 응답합니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "201", description = "저장 완료", useReturnTypeSchema = true)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "400", description = "필수값 누락, 형식 오류, 정시가 아닌 시각 또는 잘못된 시간 범위",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(name = "잘못된 시간 범위", value = """
              {
                "isSuccess": false,
                "code": "COMMON400",
                "message": "시작 시각은 종료 시각보다 빨라야 합니다."
              }
              """)))
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "409", description = "이미 저장한 시간 또는 개수 제한",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = {
              @ExampleObject(name = "이미 저장한 시간", value = """
                  {
                    "isSuccess": false,
                    "code": "SAVED_TIME_DUPLICATED",
                    "message": "이미 저장한 시간입니다."
                  }
                  """),
              @ExampleObject(name = "개수 제한", value = """
                  {
                    "isSuccess": false,
                    "code": "SAVED_TIME_LIMIT_REACHED",
                    "message": "자주 쓰는 시간은 최대 4개까지 저장할 수 있습니다."
                  }
                  """)
          }))
  ResponseEntity<ApiResponse<SavedTimeResponse>> addSavedTime(
      @Parameter(hidden = true) UserDetails principal,
      @Valid SavedTimeRequest request);

  @Operation(
      summary = "자주 쓰는 시간 삭제",
      description = "목록 조회나 저장 응답의 `id`로 하나를 삭제합니다.")
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "204", description = "삭제 완료", content = @Content)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "400", description = "숫자가 아닌 ID",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(value = """
              {
                "isSuccess": false,
                "code": "COMMON400",
                "message": "잘못된 요청입니다."
              }
              """)))
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "404", description = "이미 삭제했거나 내가 저장하지 않은 시간",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = @ExampleObject(value = """
              {
                "isSuccess": false,
                "code": "SAVED_TIME_NOT_FOUND",
                "message": "저장한 시간을 찾을 수 없습니다."
              }
              """)))
  ResponseEntity<Void> deleteSavedTime(
      @Parameter(hidden = true) UserDetails principal,
      @Parameter(description = "저장한 시간의 ID", example = "7") Long savedTimeId);

  @Operation(
      summary = "이전 조건 조회",
      description = """
          - 조건 시트의 [이전 설정 불러오기]에 쓰는, 마지막으로 적용한 조건을 반환합니다. 저장한 적이 없으면 `matchTypes`는 빈 목록, `sameGenderOnly`는 `false`, `minNtrp`와 `maxNtrp`는 null입니다.
          - 필드 이름과 값이 매치 목록 필터와 같습니다. null인 값은 빼고 그대로 보낼 수 있습니다. 매치 목록에 자동으로 적용하지는 않습니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "조회 성공", useReturnTypeSchema = true,
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, examples = {
          @ExampleObject(name = "저장한 조건", value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다.",
                "result": {
                  "matchTypes": ["SINGLES", "DOUBLES"],
                  "sameGenderOnly": true,
                  "minNtrp": 2.5,
                  "maxNtrp": 3.5
                }
              }
              """),
          @ExampleObject(name = "저장한 적 없음", value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다.",
                "result": {
                  "matchTypes": [],
                  "sameGenderOnly": false,
                  "minNtrp": null,
                  "maxNtrp": null
                }
              }
              """)
      }))
  ResponseEntity<ApiResponse<RecentConditionsResponse>> getRecentConditions(
      @Parameter(hidden = true) UserDetails principal);

  @Operation(
      summary = "이전 조건 저장",
      description = """
          - 조건 시트에서 [적용]을 누를 때 적용한 조건을 보냅니다. 매치 목록 조회만으로는 저장하지 않습니다.
          - 회원당 마지막 한 벌만 저장하고 저장한 값을 반환합니다. 보낸 값으로 전체를 교체합니다.
          - 모두 선택값입니다. 생략하거나 null이면 빈 목록, `false`, null로 저장하므로, 유지할 값도 함께 보내야 합니다. 모두 비우면 저장한 적이 없는 상태와 같습니다.
          - `sameGenderOnly`가 `true`이면 `MIXED_DOUBLES`를 함께 선택할 수 없습니다.
          - `minNtrp`, `maxNtrp`는 1.0~4.0을 0.5 단위로 보내며 한쪽만 보내도 됩니다. `4.0+`는 숫자 4.0으로 보냅니다.
          - 프로필의 선호 경기 조건과 따로 저장하며 서로 바꾸지 않습니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "저장 완료", useReturnTypeSchema = true)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "400", description = "형식 오류, 함께 선택할 수 없는 조건 또는 잘못된 NTRP 범위",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class),
          examples = {
              @ExampleObject(name = "동성만과 혼합복식", value = """
                  {
                    "isSuccess": false,
                    "code": "COMMON400",
                    "message": "동성만 매칭과 혼합복식은 함께 선택할 수 없습니다."
                  }
                  """),
              @ExampleObject(name = "잘못된 NTRP 범위", value = """
                  {
                    "isSuccess": false,
                    "code": "COMMON400",
                    "message": "NTRP는 1.0부터 4.0까지 0.5 단위로, 최솟값이 최댓값보다 크지 않게 입력해 주세요."
                  }
                  """)
          }))
  ResponseEntity<ApiResponse<RecentConditionsResponse>> saveRecentConditions(
      @Parameter(hidden = true) UserDetails principal,
      @Valid RecentConditionsRequest request);
}
