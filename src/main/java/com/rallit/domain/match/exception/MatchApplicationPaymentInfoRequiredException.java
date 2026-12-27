package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.exception.GeneralException;

public class MatchApplicationPaymentInfoRequiredException extends GeneralException {

	public MatchApplicationPaymentInfoRequiredException() {
		super(MatchApplicationErrorStatus.PAYMENT_INFO_REQUIRED);
	}
}
