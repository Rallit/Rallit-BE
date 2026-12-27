package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.exception.GeneralException;

public class MatchApplicationNotRejectedException extends GeneralException {

	public MatchApplicationNotRejectedException() {
		super(MatchApplicationErrorStatus.APPLICATION_NOT_REJECTED);
	}
}
