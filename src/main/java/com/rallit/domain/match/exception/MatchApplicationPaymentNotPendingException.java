package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.exception.GeneralException;

public class MatchApplicationPaymentNotPendingException extends GeneralException {

	public MatchApplicationPaymentNotPendingException() {
		super(MatchApplicationErrorStatus.PAYMENT_NOT_PENDING);
	}
}
