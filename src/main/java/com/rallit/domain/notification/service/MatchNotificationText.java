package com.rallit.domain.notification.service;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.rallit.domain.match.entity.Match;
import com.rallit.global.config.TimeConfig;

final class MatchNotificationText {

	private static final DateTimeFormatter STARTS_AT = DateTimeFormatter.ofPattern("M.d(E) H'시'", Locale.KOREAN)
			.withZone(TimeConfig.SERVICE_ZONE);

	private MatchNotificationText() {
	}

	static String summary(Match match) {
		var slot = match.getCourtSlot();
		return STARTS_AT.format(slot.getStartsAt()) + " · " + slot.getCourt().getName();
	}
}
