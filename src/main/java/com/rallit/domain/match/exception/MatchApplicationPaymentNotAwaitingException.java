package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.exception.GeneralException;

public class MatchApplicationPaymentNotAwaitingException extends GeneralException {

	public MatchApplicationPaymentNotAwaitingException() {
		super(MatchApplicationErrorStatus.PAYMENT_NOT_AWAITING);
	}
}
