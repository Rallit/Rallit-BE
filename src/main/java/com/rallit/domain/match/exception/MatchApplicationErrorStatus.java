package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.code.BaseErrorCode;
import com.rallit.global.apiPayload.code.ErrorReasonDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
@AllArgsConstructor
public enum MatchApplicationErrorStatus implements BaseErrorCode {

	ONBOARDING_REQUIRED(HttpStatus.FORBIDDEN, "온보딩을 완료한 회원만 참가 신청할 수 있습니다."),
	HOST_NOT_ALLOWED(HttpStatus.FORBIDDEN, "본인이 개설한 매치에는 신청할 수 없습니다."),
	GENDER_NOT_RECRUITED(HttpStatus.FORBIDDEN, "모집 대상 성별이 아닙니다."),
	NOT_MATCH_HOST(HttpStatus.FORBIDDEN, "매치를 개설한 호스트만 참가 신청을 관리할 수 있습니다."),
	APPLICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "참가 신청 내역을 찾을 수 없습니다."),
	APPLICATION_DUPLICATED(HttpStatus.CONFLICT, "이미 진행 중인 참가 신청이 있습니다."),
	APPLICATION_REJECTED(HttpStatus.CONFLICT, "호스트가 거절한 매치에는 다시 신청할 수 없습니다."),
	APPLICATION_NOT_CANCELABLE(HttpStatus.CONFLICT, "현재 상태에서는 참가 신청을 취소할 수 없습니다."),
	APPLICATION_CANCEL_CLOSED(HttpStatus.CONFLICT, "경기가 시작된 뒤에는 참가 신청을 취소할 수 없습니다."),
	INVALID_CANCEL_REASON(HttpStatus.BAD_REQUEST, "선택할 수 없는 취소 사유입니다."),
	APPLICATION_NOT_PENDING(HttpStatus.CONFLICT, "수락 또는 거절을 기다리는 참가 신청이 아닙니다."),
	APPLICATION_NOT_REJECTED(HttpStatus.CONFLICT, "거절한 참가 신청만 되돌릴 수 있습니다."),
	ACCEPT_DUE_PASSED(HttpStatus.CONFLICT, "수락 기한이 지난 참가 신청입니다."),
	PAYMENT_NOT_PENDING(HttpStatus.CONFLICT, "입금을 기다리는 참가 신청이 아닙니다."),
	PAYMENT_INFO_REQUIRED(HttpStatus.CONFLICT, "결제 화면에서 신청자 정보를 먼저 입력해 주세요."),
	PAYMENT_DUE_PASSED(HttpStatus.CONFLICT, "입금 기한이 지났습니다."),
	PAYMENT_NOT_AWAITING(HttpStatus.CONFLICT, "입금 확인을 기다리는 참가 신청이 아닙니다."),
	PAYMENT_NOT_REPORTED(HttpStatus.CONFLICT, "송금했다고 알린 참가 신청이 아닙니다."),
	PAYMENT_CONFIRM_CLOSED(HttpStatus.CONFLICT, "경기가 시작된 매치는 입금을 확인할 수 없습니다."),
	PAYMENT_REJECT_CLOSED(HttpStatus.CONFLICT, "경기가 시작된 매치는 입금 안 됨으로 처리할 수 없습니다."),
	RECRUITMENT_FULL(HttpStatus.CONFLICT, "해당 성별의 모집 인원이 모두 찼습니다."),
	SEAT_UNAVAILABLE(HttpStatus.CONFLICT, "해당 성별의 잔여석이 없습니다.");

	private final HttpStatus httpStatus;
	private final String message;

	@Override
	public ErrorReasonDTO getReason() {
		return ErrorReasonDTO.builder()
				.isSuccess(false)
				.code(name())
				.message(message)
				.build();
	}

	@Override
	public ErrorReasonDTO getReasonHttpStatus() {
		return ErrorReasonDTO.builder()
				.isSuccess(false)
				.code(name())
				.message(message)
				.httpStatus(httpStatus)
				.build();
	}
}
