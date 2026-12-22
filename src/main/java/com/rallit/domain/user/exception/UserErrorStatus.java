package com.rallit.domain.user.exception;

import com.rallit.global.apiPayload.code.BaseErrorCode;
import com.rallit.global.apiPayload.code.ErrorReasonDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@RequiredArgsConstructor
public enum UserErrorStatus implements BaseErrorCode {
  INVALID_ACTIVITY_AREA(HttpStatus.BAD_REQUEST, "COMMON400", "활동 지역을 확인해 주세요."),
  INVALID_MATCH_PREFERENCES(HttpStatus.BAD_REQUEST, "COMMON400", "동성만 매칭과 혼합복식은 함께 선택할 수 없습니다."),
  INVALID_PLAYER_NTRP(HttpStatus.BAD_REQUEST, "COMMON400",
      "NTRP는 1.0부터 4.0까지 0.5 단위로, 최솟값이 최댓값보다 크지 않게 입력해 주세요."),
  INVALID_TENNIS_START(HttpStatus.BAD_REQUEST, "COMMON400", "테니스 시작 시기를 확인해 주세요."),
  NICKNAME_CONFLICT(HttpStatus.CONFLICT, "NICKNAME_CONFLICT", "이미 사용 중인 닉네임입니다."),
  ONBOARDING_REQUIRED(HttpStatus.FORBIDDEN, "COMMON403", "온보딩을 완료한 회원만 이용할 수 있습니다."),
  ONBOARDING_ALREADY_COMPLETED(HttpStatus.CONFLICT, "COMMON409", "이미 온보딩을 완료했습니다."),
  USER_NOT_FOUND(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "회원을 찾을 수 없습니다.");

  private final HttpStatus status;
  private final String code;
  private final String message;

  @Override
  public ErrorReasonDTO getReason() {
    return reason().build();
  }

  @Override
  public ErrorReasonDTO getReasonHttpStatus() {
    return reason().httpStatus(status).build();
  }

  private ErrorReasonDTO.ErrorReasonDTOBuilder reason() {
    return ErrorReasonDTO.builder().isSuccess(false).code(code).message(message);
  }
}
