package com.rallit.domain.match.exception;

import com.rallit.global.apiPayload.exception.GeneralException;

public class MatchApplicationPaymentNotReportedException extends GeneralException {

	public MatchApplicationPaymentNotReportedException() {
		super(MatchApplicationErrorStatus.PAYMENT_NOT_REPORTED);
	}
}
