package com.rallit.domain.user.controller.swagger;

import com.rallit.domain.user.dto.RefundAccountRequest;
import com.rallit.domain.user.dto.RefundAccountResponse;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "환불 계좌")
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
public interface RefundAccountSwagger {

  @Operation(
      summary = "환불 계좌 조회 (MY-02-01, MY-02-02)",
      description = """
          - 등록하지 않았거나 삭제했으면 `result.account`가 `null`입니다. 이때 계좌 정보 추가하기 배너를 보여 줍니다.
          - 본인 계좌만 조회하며 계좌번호는 가리지 않고 전체를 반환합니다.
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "조회 성공", useReturnTypeSchema = true,
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, examples = {
          @ExampleObject(name = "계좌 있음", value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다.",
                "result": {
                  "account": {
                    "bank": "SHINHAN",
                    "bankName": "신한은행",
                    "accountNumber": "110123456789",
                    "accountHolder": "정은수"
                  }
                }
              }
              """),
          @ExampleObject(name = "계좌 없음", value = """
              {
                "isSuccess": true,
                "code": "COMMON200",
                "message": "성공입니다.",
                "result": {"account": null}
              }
              """)
      }))
  ResponseEntity<ApiResponse<RefundAccountResponse>> get(
      @Parameter(hidden = true) UserDetails principal);

  @Operation(
      summary = "환불 계좌 등록·수정 (MY-02-01-a, MY-02-03)",
      description = """
          - 회원마다 계좌는 하나입니다. 계좌가 없으면 등록하고, 있으면 보낸 값으로 바꿉니다.
          - 세 항목 모두 필수입니다. 일부만 수정해도 나머지 값을 함께 보내야 합니다.
          - 예금주와 계좌번호가 실제로 맞는지는 확인하지 않습니다.
          - 은행 목록은 아래와 같습니다. 이름은 응답의 `bankName`으로도 반환합니다.

          | `bank` | 이름 |
          | --- | --- |
          | `KAKAO_BANK` | 카카오뱅크 |
          | `TOSS_BANK` | 토스뱅크 |
          | `KOOKMIN` | 국민은행 |
          | `SHINHAN` | 신한은행 |
          | `WOORI` | 우리은행 |
          | `HANA` | 하나은행 |
          | `NONGHYUP` | 농협은행 |
          | `IBK` | 기업은행 |
          | `K_BANK` | 케이뱅크 |
          | `SC_FIRST` | SC제일은행 |
          | `SAEMAUL` | 새마을금고 |
          | `SHINHYUP` | 신협 |
          | `POST_OFFICE` | 우체국 |
          | `SUHYUP` | 수협은행 |
          | `BUSAN` | 부산은행 |
          | `KYONGNAM` | 경남은행 |
          | `IM_BANK` | iM뱅크 |
          | `GWANGJU` | 광주은행 |
          | `JEONBUK` | 전북은행 |
          | `JEJU` | 제주은행 |
          | `KDB` | 산업은행 |
          | `CITI` | 씨티은행 |
          """)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "200", description = "저장 완료", useReturnTypeSchema = true)
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "400", description = "필수값 누락, 목록에 없는 은행, 계좌번호나 예금주 형식 오류",
      content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(implementation = ApiResponse.class)))
  ResponseEntity<ApiResponse<RefundAccountResponse>> save(
      @Parameter(hidden = true) UserDetails principal,
      @Valid RefundAccountRequest request);

  @Operation(
      summary = "환불 계좌 삭제 (MY-02-04)",
      description = "등록한 계좌가 없어도 204입니다. 삭제한 뒤 다시 등록할 수 있습니다.")
  @io.swagger.v3.oas.annotations.responses.ApiResponse(
      responseCode = "204", description = "삭제 완료 또는 등록한 계좌 없음")
  ResponseEntity<Void> delete(@Parameter(hidden = true) UserDetails principal);
}
