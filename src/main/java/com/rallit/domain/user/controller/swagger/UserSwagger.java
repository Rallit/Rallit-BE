package com.rallit.domain.user.controller.swagger;

import static com.rallit.domain.user.entity.OnboardingProfile.NICKNAME_PATTERN;

import com.rallit.domain.user.dto.AccountResponse;
import com.rallit.domain.user.dto.MatchPreferencesRequest;
import com.rallit.domain.user.dto.NicknameAvailabilityResponse;
import com.rallit.domain.user.dto.OnboardingRequest;
import com.rallit.domain.user.dto.ProfileUpdateRequest;
import com.rallit.domain.user.dto.ProposalSettingRequest;
import com.rallit.domain.user.dto.UserResponse;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.security.authentication.UserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "회원")
@SecurityRequirement(name = "bearerAuth")
public interface UserSwagger {

  String ONBOARDING_REQUIRED_EXAMPLE = """
      {
        "isSuccess": false,
        "code": "COMMON403",
        "message": "온보딩을 완료한 회원만 이용할 수 있습니다."
      }
      """;

  @Operation(
      summary = "내 회원 정보 조회",
      description = "`result.onboardingCompleted`가 `false`이면 온보딩 화면으로 이동합니다.")
  ResponseEntity<ApiResponse<UserResponse>> me(
      UserDetails principal);

  @Operation(
      summary = "내 계정 조회",
      description = """
          - 설정의 내 계정 화면에서 쓰는 로그인 방법, 이메일, 가입일입니다.
          - 이메일은 카카오나 구글에서 받은 값이며, 바뀌면 다음에 로그인할 때 반영합니다.
          """)
  ResponseEntity<ApiResponse<AccountResponse>> account(
      UserDetails principal);

  @Operation(
      summary = "온보딩 완료",
      description = """
          - 내 기본 닉네임을 사용할 수 있습니다. 중복 여부는 영문 대소문자를 구분하지 않습니다.
          - `sameGenderOnly`, `preferredMatchTypes`, `activityAreaCodes`, `preferredTimeSlots`는 선택값입니다. 생략하거나 `null`이면 `false`와 빈 목록으로 저장합니다.
          - `activityAreaCodes`는 최대 3개까지 보낼 수 있습니다.
          - `sameGenderOnly`가 `true`이면 `MIXED_DOUBLES`를 함께 선택할 수 없습니다.
          - `tennisStartedOn`은 `yyyy-MM` 형식이며 1900-01부터 현재 연월(서울 기준)까지 보낼 수 있습니다.
          """,
      requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
          required = true,
          content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
              examples = {
                  @ExampleObject(name = "선호 조건 없이 보내는 예시", value = """
                      {
                        "nickname": "날쌘발리127",
                        "gender": "FEMALE",
                        "ageGroup": "TWENTIES",
                        "tennisStartedOn": "2024-11",
                        "ntrp": "4.0+"
                      }
                      """),
                  @ExampleObject(name = "가입 완료 예시", value = """
                      {
                        "nickname": "날쌘발리127",
                        "gender": "FEMALE",
                        "ageGroup": "TWENTIES",
                        "tennisStartedOn": "2024-11",
                        "ntrp": "4.0+",
                        "sameGenderOnly": false,
                        "preferredMatchTypes": ["DOUBLES", "RALLY"],
                        "activityAreaCodes": ["11440"],
                        "preferredTimeSlots": ["WEEKEND_MORNING"]
                      }
                      """)})),
      responses = {
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "200", description = "가입 완료 또는 동일 내용 재제출",
              useReturnTypeSchema = true),
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "400", description = "필수값 누락, 형식 오류 또는 유효하지 않은 선택",
              content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                  schema = @Schema(implementation = ApiResponse.class))),
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "409", description = "닉네임 중복 또는 완료 후 다른 내용 제출",
              content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                  schema = @Schema(implementation = ApiResponse.class),
                  examples = {
                      @ExampleObject(name = "닉네임 중복", value = """
                          {
                            "isSuccess": false,
                            "code": "NICKNAME_CONFLICT",
                            "message": "이미 사용 중인 닉네임입니다."
                          }
                          """),
                      @ExampleObject(name = "완료 후 다른 내용 제출", value = """
                          {
                            "isSuccess": false,
                            "code": "COMMON409",
                            "message": "이미 온보딩을 완료했습니다."
                          }
                          """)
                  }))
      })
  ResponseEntity<ApiResponse<UserResponse>> completeOnboarding(
      UserDetails principal,
      @Valid OnboardingRequest request);

  @Operation(
      summary = "프로필 수정 (MY-01-03)",
      description = """
          - 온보딩을 완료한 회원의 기본 정보와 선호 정보를 한 번에 저장합니다. 하나라도 저장할 수 없으면 모두 저장하지 않습니다.
          - 바꾸지 않은 `nickname`, `gender`, `ageGroup`도 현재 값을 보내야 합니다. 쓰던 닉네임은 그대로 보낼 수 있고, 중복 여부는 영문 대소문자를 구분하지 않습니다.
          - 내가 연 매치나 참가를 신청한 매치가 모집 중이거나 확정됐고 아직 끝나지 않았으면 성별을 바꿀 수 없습니다(GENDER_CHANGE_NOT_ALLOWED). 취소·거절·만료된 신청은 제외합니다.
          - `ntrp`와 `proposalEnabled`는 생략하거나 `null`이면 저장된 값을 유지합니다.
          - `sameGenderOnly`, `preferredMatchTypes`, `activityAreaCodes`, `preferredTimeSlots`는 생략하거나 `null`이면 `false`와 빈 목록으로 저장하므로, 유지할 값도 함께 보내야 합니다.
          - `activityAreaCodes`는 최대 3개까지 보낼 수 있습니다.
          - `sameGenderOnly`가 `true`이면 `MIXED_DOUBLES`를 함께 선택할 수 없습니다.
          - 구력은 테니스 시작 시기로 계산하고, 프로필 사진은 프로필 사진 API로 바꿉니다.
          """,
      requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
          required = true,
          content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
              examples = @ExampleObject(name = "프로필 수정 예시", value = """
                  {
                    "nickname": "테니스조아",
                    "gender": "FEMALE",
                    "ageGroup": "TWENTIES",
                    "ntrp": "2.5",
                    "sameGenderOnly": false,
                    "preferredMatchTypes": ["DOUBLES", "RALLY"],
                    "activityAreaCodes": ["11440"],
                    "preferredTimeSlots": ["WEEKEND_MORNING"],
                    "proposalEnabled": true
                  }
                  """))),
      responses = {
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "200", description = "저장 완료", useReturnTypeSchema = true),
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "400", description = "필수값 누락, 형식 오류 또는 유효하지 않은 선택",
              content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                  schema = @Schema(implementation = ApiResponse.class))),
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "403", description = "온보딩을 완료하지 않은 회원",
              content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                  schema = @Schema(implementation = ApiResponse.class),
                  examples = @ExampleObject(value = ONBOARDING_REQUIRED_EXAMPLE))),
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "409", description = "닉네임 중복 또는 성별 변경 불가",
              content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                  schema = @Schema(implementation = ApiResponse.class),
                  examples = {
                      @ExampleObject(name = "닉네임 중복", value = """
                          {
                            "isSuccess": false,
                            "code": "NICKNAME_CONFLICT",
                            "message": "이미 사용 중인 닉네임입니다."
                          }
                          """),
                      @ExampleObject(name = "성별 변경 불가", value = """
                          {
                            "isSuccess": false,
                            "code": "GENDER_CHANGE_NOT_ALLOWED",
                            "message": "진행 중인 매치나 참가 신청이 있어 성별을 바꿀 수 없습니다."
                          }
                          """)
                  }))
      })
  ResponseEntity<ApiResponse<UserResponse>> updateProfile(
      UserDetails principal,
      @Valid ProfileUpdateRequest request);

  @Operation(
      summary = "선호 경기 조건 저장",
      description = """
          - 온보딩을 완료한 회원이 프로필에서 선호 경기 조건을 저장합니다. 보낸 값으로 전체를 교체합니다.
          - `sameGenderOnly`, `preferredMatchTypes`, `activityAreaCodes`, `preferredTimeSlots`는 선택값입니다. 생략하거나 `null`이면 `false`와 빈 목록으로 저장하므로, 유지할 값도 함께 보내야 합니다.
          - `proposalEnabled`를 함께 보내면 경기 제안 받기 설정도 같이 저장합니다. 생략하거나 `null`이면 저장된 값을 유지합니다.
          - `activityAreaCodes`는 최대 3개까지 보낼 수 있습니다.
          - `sameGenderOnly`가 `true`이면 `MIXED_DOUBLES`를 함께 선택할 수 없습니다.
          - 저장된 값은 `result.profile`과 `result.proposalEnabled`에서 확인합니다.
          """,
      requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
          required = true,
          content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
              examples = @ExampleObject(name = "선호 경기 조건 저장 예시", value = """
                  {
                    "sameGenderOnly": false,
                    "preferredMatchTypes": ["DOUBLES", "RALLY"],
                    "activityAreaCodes": ["11440"],
                    "preferredTimeSlots": ["WEEKEND_MORNING"],
                    "proposalEnabled": true
                  }
                  """))),
      responses = {
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "200", description = "저장 완료", useReturnTypeSchema = true),
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "400", description = "형식 오류 또는 유효하지 않은 선택",
              content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                  schema = @Schema(implementation = ApiResponse.class))),
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "403", description = "온보딩을 완료하지 않은 회원",
              content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                  schema = @Schema(implementation = ApiResponse.class),
                  examples = @ExampleObject(value = ONBOARDING_REQUIRED_EXAMPLE)))
      })
  ResponseEntity<ApiResponse<UserResponse>> updateMatchPreferences(
      UserDetails principal,
      @Valid MatchPreferencesRequest request);

  @Operation(
      summary = "경기 제안 받기 설정",
      description = """
          - 다른 회원의 경기 제안을 받을지 켜거나 끕니다. 가입 직후 기본값은 `true`입니다.
          - 선호 경기 조건과 함께 저장할 때는 선호 경기 조건 저장 API의 `proposalEnabled`를 사용할 수 있습니다.
          - 저장된 값은 `result.proposalEnabled`에서 확인합니다.
          """,
      requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
          required = true,
          content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
              examples = @ExampleObject(name = "제안 받기 켜기", value = """
                  {
                    "proposalEnabled": true
                  }
                  """))),
      responses = {
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "200", description = "설정 완료", useReturnTypeSchema = true),
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "400", description = "`proposalEnabled` 누락 또는 형식 오류",
              content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                  schema = @Schema(implementation = ApiResponse.class))),
          @io.swagger.v3.oas.annotations.responses.ApiResponse(
              responseCode = "403", description = "온보딩을 완료하지 않은 회원",
              content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                  schema = @Schema(implementation = ApiResponse.class),
                  examples = @ExampleObject(value = ONBOARDING_REQUIRED_EXAMPLE)))
      })
  ResponseEntity<ApiResponse<UserResponse>> changeProposalSetting(
      UserDetails principal,
      @Valid ProposalSettingRequest request);

  @Operation(
      summary = "닉네임 사용 가능 여부 조회",
      description = "`result.available`이 `true`이면 사용할 수 있습니다. 내 기본 닉네임도 사용 가능합니다.")
  ResponseEntity<ApiResponse<NicknameAvailabilityResponse>> checkNickname(
      UserDetails principal,
      @Pattern(regexp = NICKNAME_PATTERN) String nickname);
}
