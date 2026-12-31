package com.rallit.domain.notification.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;

import com.rallit.global.config.TimeConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MatchReminderTimingTest {

	@ParameterizedTest
	@CsvSource({
			"2026-12-22T17:59:59.999999, 2026-12-23T14:00, ",
			"2026-12-22T18:00:00, 2026-12-23T14:00, DAY_BEFORE",
			"2026-12-23T10:59:59.999999, 2026-12-23T14:00, DAY_BEFORE",
			"2026-12-23T11:00:00, 2026-12-23T14:00, THREE_HOURS_BEFORE",
			"2026-12-23T13:59:59.999999, 2026-12-23T14:00, THREE_HOURS_BEFORE",
			"2026-12-23T14:00:00, 2026-12-23T14:00, ",
			"2026-12-22T17:59:59.999999, 2026-12-23T00:00, ",
			"2026-12-22T18:00:00, 2026-12-23T00:00, DAY_BEFORE",
			"2026-12-22T21:00:00, 2026-12-23T00:00, THREE_HOURS_BEFORE",
			"2026-12-31T18:00:00, 2027-01-01T09:00, DAY_BEFORE"})
	void picksTheReminderForTheMoment(LocalDateTime now, LocalDateTime startsAt, MatchReminderTiming expected) {
		var timing = MatchReminderTiming.at(seoul(now), seoul(startsAt));

		assertThat(timing.orElse(null)).isEqualTo(expected);
	}

	@Test
	void coversMembersAcceptedByTheTimeTheReminderIsDue() {
		Instant startsAt = seoul(LocalDateTime.parse("2026-12-23T14:00"));
		Instant evening = seoul(LocalDateTime.parse("2026-12-22T18:00"));

		assertThat(MatchReminderTiming.DAY_BEFORE.covers(evening, startsAt)).isTrue();
		assertThat(MatchReminderTiming.DAY_BEFORE.covers(evening.plusNanos(1000), startsAt)).isFalse();
		assertThat(MatchReminderTiming.THREE_HOURS_BEFORE.covers(evening.plusNanos(1000), startsAt)).isTrue();
		assertThat(MatchReminderTiming.THREE_HOURS_BEFORE.covers(null, startsAt)).isFalse();
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 6, 12, 18, 23})
	void neverStartsEarlierThanTheLongestLead(int hour) {
		Instant startsAt = seoul(LocalDateTime.of(2026, 12, 23, hour, 0));

		assertThat(Duration.between(MatchReminderTiming.DAY_BEFORE.dueAt(startsAt), startsAt))
				.isLessThan(MatchReminderTiming.LONGEST_LEAD);
	}

	private static Instant seoul(LocalDateTime time) {
		return time.atZone(TimeConfig.SERVICE_ZONE).toInstant();
	}
}
