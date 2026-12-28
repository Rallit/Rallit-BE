package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.exception.GeneralException;

public class MatchApplicationAcceptDuePassedException extends GeneralException {

	public MatchApplicationAcceptDuePassedException() {
		super(MatchApplicationErrorStatus.ACCEPT_DUE_PASSED);
	}
}
