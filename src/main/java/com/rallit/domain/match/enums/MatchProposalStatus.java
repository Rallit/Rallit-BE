package com.rallit.domain.match.enums;

import java.util.Set;

public enum MatchProposalStatus {
	PENDING,
	ACCEPTED,
	REJECTED,
	EXPIRED;

	public static final Set<MatchProposalStatus> REPLY_CHANGEABLE = Set.of(PENDING, REJECTED);
}
