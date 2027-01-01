package com.rallit.domain.match.enums;

import java.util.Set;

public enum MatchApplicationStatus {
	PENDING,
	PAYMENT_PENDING,
	PAYMENT_REPORTED,
	CONFIRMED,
	REJECTED,
	CANCELED,
	EXPIRED;

	public static final Set<MatchApplicationStatus> ACTIVE = Set.of(PENDING, PAYMENT_PENDING, PAYMENT_REPORTED,
			CONFIRMED);

	public static final Set<MatchApplicationStatus> CLOSED = Set.of(REJECTED, CANCELED, EXPIRED);

	public static final Set<MatchApplicationStatus> SEAT_OCCUPYING = Set.of(PAYMENT_REPORTED, CONFIRMED);

	public static final Set<MatchApplicationStatus> SEAT_WAITING = Set.of(PENDING, PAYMENT_PENDING);

	public static final Set<MatchApplicationStatus> AWAITING_PAYMENT = Set.of(PAYMENT_PENDING, PAYMENT_REPORTED);

	public static final Set<MatchApplicationStatus> UNCONFIRMED = Set.of(PENDING, PAYMENT_PENDING, PAYMENT_REPORTED);

	public static final Set<MatchApplicationStatus> REAPPLY_BLOCKING = Set.of(PENDING, PAYMENT_PENDING,
			PAYMENT_REPORTED, CONFIRMED, REJECTED);
}
