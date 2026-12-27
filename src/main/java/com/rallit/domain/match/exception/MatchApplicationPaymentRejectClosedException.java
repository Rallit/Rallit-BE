package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.exception.GeneralException;

public class MatchApplicationPaymentRejectClosedException extends GeneralException {

	public MatchApplicationPaymentRejectClosedException() {
		super(MatchApplicationErrorStatus.PAYMENT_REJECT_CLOSED);
	}
}
