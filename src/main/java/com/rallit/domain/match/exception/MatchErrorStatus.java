package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.code.BaseErrorCode;
import com.rallit.global.apiPayload.code.ErrorReasonDTO;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum MatchErrorStatus implements BaseErrorCode {

	MATCH_NOT_FOUND(HttpStatus.NOT_FOUND, "매치를 찾을 수 없습니다."),
	MATCH_ONBOARDING_REQUIRED(HttpStatus.FORBIDDEN, "온보딩을 완료한 회원만 매치를 조회할 수 있습니다."),
	MATCH_REQUEST_ONBOARDING_REQUIRED(MATCH_ONBOARDING_REQUIRED, "온보딩을 완료해야 매치 요청 기능을 이용할 수 있습니다."),
	MATCH_INVALID_TIME_RANGE(HttpStatus.BAD_REQUEST, "조회 시작 시간은 종료 시간보다 빨라야 합니다."),
	MATCH_INVALID_SEARCH_AREA(HttpStatus.BAD_REQUEST, "지원하지 않는 자치구가 포함되어 있습니다."),
	MATCH_INVALID_SEARCH_NTRP(HttpStatus.BAD_REQUEST, "검색 NTRP는 1.0부터 4.0+까지 0.5 단위로 최솟값과 최댓값을 순서대로 입력해 주세요."),
	MATCH_INVALID_RECRUITMENT_NTRP(HttpStatus.BAD_REQUEST, "모집 NTRP는 1.0부터 4.0+까지 0.5 단위로 선택해야 합니다."),
	MATCH_PAGE_OUT_OF_RANGE(HttpStatus.BAD_REQUEST, "요청한 페이지가 매치 목록의 범위를 벗어났습니다."),
	MATCH_REQUEST_INVALID_DATE(HttpStatus.BAD_REQUEST, "매칭 요청 날짜는 오늘부터 14일 이내로 선택해 주세요."),
	MATCH_REQUEST_PAST_START_TIME(HttpStatus.BAD_REQUEST, "오늘만 선택한 매칭 요청은 현재 시각보다 늦은 시작 시각을 선택해 주세요."),
	MATCH_REQUEST_INVALID_PREFERENCES(HttpStatus.BAD_REQUEST, "동성만 모집하는 매치를 찾을 때는 혼합복식을 선택할 수 없습니다."),
	MATCH_REQUEST_NOT_FOUND(HttpStatus.NOT_FOUND, "매칭 요청을 찾을 수 없습니다."),
	MATCH_REQUEST_LIMIT_REACHED(HttpStatus.CONFLICT, "활성 매칭 요청을 최대 3개까지 저장할 수 있습니다."),
	MATCH_NOT_RECRUITING(HttpStatus.CONFLICT, "모집 중인 매치가 아닙니다."),
	MATCH_RECRUITMENT_CLOSED(HttpStatus.CONFLICT, "모집 기한이 지난 매치입니다."),
	MATCH_CANCELED(HttpStatus.CONFLICT, "호스트가 취소한 매치입니다."),
	MATCH_NOT_HOST(HttpStatus.FORBIDDEN, "매치를 개설한 호스트만 매치를 취소할 수 있습니다."),
	MATCH_FOLLOW_UP_NOT_HOST(MATCH_NOT_HOST, "매치를 개설한 호스트만 인원 미달 후속 조치를 선택할 수 있습니다."),
	MATCH_PROPOSAL_NOT_HOST(MATCH_NOT_HOST, "내가 연 매치로만 경기를 제안할 수 있습니다."),
	MATCH_NOT_CANCELABLE(HttpStatus.CONFLICT, "이미 취소됐거나 끝난 매치는 취소할 수 없습니다."),
	MATCH_CANCEL_CLOSED(HttpStatus.CONFLICT, "경기가 시작된 뒤에는 매치를 취소할 수 없습니다."),
	MATCH_NOT_UNDER_CAPACITY(HttpStatus.CONFLICT, "인원 미달 후속 조치를 선택할 수 있는 매치가 아닙니다."),
	MATCH_NO_PARTICIPANTS(HttpStatus.CONFLICT, "자리를 잡은 참가자가 없어 지금 인원으로 진행할 수 없습니다."),
	MATCH_CANCEL_DETAIL_REQUIRED(HttpStatus.BAD_REQUEST, "기타를 선택하면 취소 사유를 직접 입력해 주세요."),
	MATCH_CREATE_ONBOARDING_REQUIRED(MATCH_ONBOARDING_REQUIRED, "온보딩을 완료해야 매치를 개설할 수 있습니다."),
	MATCH_PROPOSAL_ONBOARDING_REQUIRED(MATCH_ONBOARDING_REQUIRED, "온보딩을 완료해야 경기를 제안할 수 있습니다."),
	MATCH_INVALID_SCHEDULE(HttpStatus.BAD_REQUEST, "예약 종료 시각은 시작 시각보다 늦어야 합니다."),
	MATCH_TIME_NOT_ON_THE_HOUR(HttpStatus.BAD_REQUEST, "이용 시간은 정시 단위로 선택해 주세요."),
	MATCH_RESERVATION_DATE_OUT_OF_RANGE(HttpStatus.BAD_REQUEST, "예약 날짜는 오늘부터 14일 뒤까지 선택해 주세요."),
	MATCH_START_TOO_SOON(HttpStatus.BAD_REQUEST, "경기 시작 2시간 전까지 참가자를 모집할 수 있는 예약만 등록할 수 있습니다."),
	MATCH_INVALID_RECRUIT_COUNT(HttpStatus.BAD_REQUEST, "호스트를 포함한 전체 인원은 2명 이상 6명 이하로 모집해 주세요."),
	MATCH_SAME_GENDER_CONFLICT(HttpStatus.BAD_REQUEST,
			"동성만 모집할 때는 호스트와 같은 성별만 모집할 수 있으며 혼합복식을 선택할 수 없습니다."),
	MATCH_TYPE_GENDER_CONFLICT(HttpStatus.BAD_REQUEST, "선택한 경기 방식과 호스트를 포함한 성별 구성이 맞지 않습니다."),
	MATCH_DUPLICATED(HttpStatus.CONFLICT, "같은 코트 번호에 시간이 겹치는 매치를 이미 개설했습니다."),
	RESERVATION_SCAN_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "예약 내역 자동 입력을 지금 이용할 수 없습니다. 직접 입력해 주세요."),
	RESERVATION_SCAN_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "예약 내역 분석 요청이 많습니다. 잠시 후 다시 시도하거나 직접 입력해 주세요.");

	private final HttpStatus httpStatus;
	private final String message;
	private final String responseCode;

	MatchErrorStatus(HttpStatus httpStatus, String message) {
		this.httpStatus = httpStatus;
		this.message = message;
		this.responseCode = name();
	}

	MatchErrorStatus(MatchErrorStatus existing, String message) {
		this.httpStatus = existing.httpStatus;
		this.message = message;
		this.responseCode = existing.responseCode;
	}

	@Override
	public ErrorReasonDTO getReason() {
		return ErrorReasonDTO.builder()
				.isSuccess(false)
				.code(responseCode)
				.message(message)
				.build();
	}

	@Override
	public ErrorReasonDTO getReasonHttpStatus() {
		return ErrorReasonDTO.builder()
				.isSuccess(false)
				.code(responseCode)
				.message(message)
				.httpStatus(httpStatus)
				.build();
	}
}
