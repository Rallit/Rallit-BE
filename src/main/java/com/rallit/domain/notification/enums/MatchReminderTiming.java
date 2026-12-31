package com.rallit.domain.notification.enums;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import com.rallit.global.config.TimeConfig;

public enum MatchReminderTiming {
	DAY_BEFORE {
		@Override
		public Instant dueAt(Instant startsAt) {
			return LocalDate.ofInstant(startsAt, TimeConfig.SERVICE_ZONE).minusDays(1).atTime(EVENING)
					.atZone(TimeConfig.SERVICE_ZONE).toInstant();
		}
	},
	THREE_HOURS_BEFORE {
		@Override
		public Instant dueAt(Instant startsAt) {
			return startsAt.minus(Duration.ofHours(3));
		}
	};

	public static final Duration LONGEST_LEAD = Duration.ofHours(30);

	private static final LocalTime EVENING = LocalTime.of(18, 0);

	public abstract Instant dueAt(Instant startsAt);

	public boolean covers(Instant confirmedAt, Instant startsAt) {
		return confirmedAt != null && !confirmedAt.isAfter(dueAt(startsAt));
	}

	public static Optional<MatchReminderTiming> at(Instant now, Instant startsAt) {
		if (!now.isBefore(startsAt) || now.isBefore(DAY_BEFORE.dueAt(startsAt))) {
			return Optional.empty();
		}
		return Optional.of(now.isBefore(THREE_HOURS_BEFORE.dueAt(startsAt)) ? DAY_BEFORE : THREE_HOURS_BEFORE);
	}
}
