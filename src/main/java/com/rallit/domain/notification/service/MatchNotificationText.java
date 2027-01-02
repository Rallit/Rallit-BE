package com.rallit.domain.notification.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.global.config.TimeConfig;

final class MatchNotificationText {

	private static final DateTimeFormatter DATE_AND_HOUR = DateTimeFormatter.ofPattern("M.d(E) H'시'", Locale.KOREAN)
			.withZone(TimeConfig.SERVICE_ZONE);

	private static final DateTimeFormatter PAYMENT_DUE_AT = DateTimeFormatter.ofPattern("M.d(E) H:mm", Locale.KOREAN)
			.withZone(TimeConfig.SERVICE_ZONE);

	private MatchNotificationText() {
	}

	static String paymentDue(MatchApplication application) {
		return String.format(Locale.KOREAN, "%s까지 %,d원을 입금해 주세요.",
				PAYMENT_DUE_AT.format(application.getPaymentDueAt()), application.getMatch().paymentAmount());
	}

	static String summary(Match match) {
		var slot = match.getCourtSlot();
		return dateAndHour(slot.getStartsAt()) + " · " + slot.getCourt().getName();
	}

	static String dateAndHour(Instant instant) {
		return DATE_AND_HOUR.format(instant);
	}

	static String dayAndHour(Instant startsAt, Instant now) {
		var start = startsAt.atZone(TimeConfig.SERVICE_ZONE);
		boolean today = start.toLocalDate().equals(LocalDate.ofInstant(now, TimeConfig.SERVICE_ZONE));
		return (today ? "오늘 " : "내일 ") + start.getHour() + "시";
	}
}
