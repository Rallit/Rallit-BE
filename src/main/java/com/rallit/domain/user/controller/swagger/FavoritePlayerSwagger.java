package com.rallit.domain.user.controller.swagger;

import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.security.authentication.UserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "플레이어")
@SecurityRequirement(name = "bearerAuth")
@io.swagger.v3.oas.annotations.responses.ApiResponse(
    responseCode = "403", description = "온보딩을 완료하지 않은 회원",
    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
        schema = @Schema(implementation = ApiResponse.class),
        examples = @ExampleObject(value = UserSwagger.ONBOARDING_REQUIRED_EXAMPLE)))
public interface FavoritePlayerSwagger {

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
