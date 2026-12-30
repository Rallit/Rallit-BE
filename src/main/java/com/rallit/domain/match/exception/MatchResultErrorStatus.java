package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.code.BaseErrorCode;
import com.rallit.global.apiPayload.code.ErrorReasonDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
@AllArgsConstructor
public enum MatchResultErrorStatus implements BaseErrorCode {

	GAME_WINNER_REQUIRED(HttpStatus.BAD_REQUEST, "이긴 사람을 1명 이상 선택해 주세요."),
	GAME_LOSER_REQUIRED(HttpStatus.BAD_REQUEST, "진 사람이나 기권한 사람을 1명 이상 선택해 주세요."),
	GAME_SIDE_CONFLICT(HttpStatus.BAD_REQUEST, "이긴 쪽에 고른 사람은 진 쪽이나 기권에 함께 고를 수 없습니다."),
	PLAYER_NOT_IN_MATCH(HttpStatus.BAD_REQUEST, "이 매치에 참가한 사람만 선택할 수 있습니다."),
	REPORT_DETAIL_REQUIRED(HttpStatus.BAD_REQUEST, "기타를 선택하면 신고 내용을 10자 이상 100자 이하로 입력해 주세요."),
	ATTENDANCE_SELF_NOT_ALLOWED(HttpStatus.FORBIDDEN, "본인의 참석 여부는 바꿀 수 없습니다."),
	GAME_NOT_FOUND(HttpStatus.NOT_FOUND, "게임 기록을 찾을 수 없습니다. 다른 참가자가 이미 삭제했을 수 있습니다."),
	MATCH_NOT_ENDED(HttpStatus.CONFLICT, "경기가 끝난 뒤에 결과를 입력할 수 있습니다."),
	RESULT_INPUT_CLOSED(HttpStatus.CONFLICT, "결과가 확정되어 더 이상 수정할 수 없습니다."),
	GAME_ALREADY_MODIFIED(HttpStatus.CONFLICT, "다른 참가자가 먼저 수정했습니다. 최신 기록을 확인해 주세요."),
	ATTENDANCE_RANKED_ONLY(HttpStatus.CONFLICT, "랭킹 매치에서만 참석을 표시할 수 있습니다."),
	RESULT_NOT_CONFIRMED(HttpStatus.CONFLICT, "결과가 확정된 뒤에 신고할 수 있습니다."),
	RESULT_VOID(HttpStatus.CONFLICT, "이미 무효 처리된 결과입니다."),
	RESULT_ALREADY_REPORTED(HttpStatus.CONFLICT, "이미 신고한 결과입니다."),
	REPORT_CLOSED(HttpStatus.CONFLICT, "신고 기간이 지났습니다.");

	private final HttpStatus httpStatus;
	private final String message;

	@Override
	public ErrorReasonDTO getReason() {
		return ErrorReasonDTO.builder().isSuccess(false).code(name()).message(message).build();
	}

	@Override
	public ErrorReasonDTO getReasonHttpStatus() {
		return ErrorReasonDTO.builder().isSuccess(false).code(name()).message(message).httpStatus(httpStatus).build();
	}
}
