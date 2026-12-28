package com.rallit.domain.match.enums;

import java.util.Set;

public enum MatchApplicationExpireReason {
	ACCEPT_DUE_PASSED,
	PAYMENT_DUE_PASSED,
	PAYMENT_NOT_RECEIVED,
	MATCH_STARTED,
	RECRUITMENT_FILLED,
	CONFIRMED_WITH_CURRENT_PLAYERS;

	public static final Set<MatchApplicationExpireReason> NOTIFIED_ONLY_BEFORE_START = Set.of(ACCEPT_DUE_PASSED,
			PAYMENT_DUE_PASSED);
}
