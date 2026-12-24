package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.code.BaseErrorCode;
import com.rallit.global.apiPayload.code.ErrorReasonDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
@AllArgsConstructor
public enum MatchProposalErrorStatus implements BaseErrorCode {

	PROPOSAL_MATCH_REQUIRED(HttpStatus.BAD_REQUEST, "내가 연 매치와 새로 입력한 경기 중 하나로만 제안해 주세요."),
	PROPOSAL_TO_SELF(HttpStatus.BAD_REQUEST, "본인에게는 경기를 제안할 수 없습니다."),
	RECIPIENT_NOT_ACCEPTING_PROPOSALS(HttpStatus.CONFLICT, "지금 경기 제안을 받지 않는 회원입니다."),
	RECIPIENT_ALREADY_APPLIED(HttpStatus.CONFLICT, "이 매치에 이미 신청했거나 참가 중인 회원입니다."),
	PROPOSAL_DUPLICATED(HttpStatus.CONFLICT, "이미 이 매치로 제안한 회원입니다."),
	PROPOSAL_REJECTED(HttpStatus.CONFLICT, "제안을 거절한 회원에게는 같은 매치로 다시 제안할 수 없습니다."),
	PROPOSAL_NOT_FOUND(HttpStatus.NOT_FOUND, "받은 제안을 찾을 수 없습니다."),
	PROPOSAL_EXPIRED(HttpStatus.CONFLICT, "이미 만료된 제안입니다."),
	PROPOSAL_NOT_PENDING(HttpStatus.CONFLICT, "이미 답장한 제안입니다."),
	PROPOSAL_NOT_REJECTED(HttpStatus.CONFLICT, "거절한 제안만 되돌릴 수 있습니다.");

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
