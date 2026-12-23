package com.rallit.domain.match.dto.request;

import java.time.LocalTime;
import java.time.temporal.ChronoField;

public final class MatchTime {

	public static final String PATTERN = "(?:[01][0-9]|2[0-3]):[0-5][0-9]";
	public static final String END_PATTERN = PATTERN + "|24:00";

	private static final String END_OF_DAY = "24:00";
	private static final int MINUTES_PER_DAY = 24 * 60;

	private MatchTime() {
	}

	public static int endMinuteOfDay(String value) {
		return END_OF_DAY.equals(value) ? MINUTES_PER_DAY : LocalTime.parse(value).get(ChronoField.MINUTE_OF_DAY);
	}
}
