package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.exception.GeneralException;

public class MatchApplicationPaymentDuePassedException extends GeneralException {

	public MatchApplicationPaymentDuePassedException() {
		super(MatchApplicationErrorStatus.PAYMENT_DUE_PASSED);
	}
}
