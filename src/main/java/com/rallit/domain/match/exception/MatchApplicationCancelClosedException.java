package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.exception.GeneralException;

public class MatchApplicationCancelClosedException extends GeneralException {

	public MatchApplicationCancelClosedException() {
		super(MatchApplicationErrorStatus.APPLICATION_CANCEL_CLOSED);
	}
}
