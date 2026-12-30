package com.rallit.domain.ranking.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;

import com.rallit.domain.ranking.model.RankingDates;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RankingPeriodTest {

	@ParameterizedTest
	@CsvSource({
			"WEEK, 2027-01-25, 2027-01-25, 2027-01-31, 6",
			"WEEK, 2027-01-31, 2027-01-25, 2027-01-31, 0",
			"WEEK, 2027-01-01, 2026-12-28, 2027-01-03, 2",
			"MONTH, 2027-01-01, 2027-01-01, 2027-01-31, 30",
			"MONTH, 2027-01-31, 2027-01-01, 2027-01-31, 0",
			"MONTH, 2027-02-10, 2027-02-01, 2027-02-28, 18",
			"MONTH, 2028-02-29, 2028-02-01, 2028-02-29, 0"
	})
	void findsTheWeekFromMondayAndTheMonthFromTheFirst(RankingPeriod period, LocalDate today, LocalDate startDate,
			LocalDate endDate, int remainingDays) {
		RankingDates dates = period.containing(today);

		assertThat(dates).isEqualTo(new RankingDates(startDate, endDate));
		assertThat(dates.remainingDays(today)).isEqualTo(remainingDays);
	}

	@ParameterizedTest
	@CsvSource({
			"WEEK, 2027-01-25, 2027-01-18, 2027-01-24",
			"WEEK, 2027-01-31, 2027-01-18, 2027-01-24",
			"WEEK, 2027-01-04, 2026-12-28, 2027-01-03",
			"MONTH, 2027-01-31, 2026-12-01, 2026-12-31",
			"MONTH, 2027-03-31, 2027-02-01, 2027-02-28"
	})
	void findsTheWeekOrMonthBefore(RankingPeriod period, LocalDate today, LocalDate startDate, LocalDate endDate) {
		assertThat(period.before(today)).isEqualTo(new RankingDates(startDate, endDate));
	}

	@Test
	void startsAndEndsAtMidnightInSeoul() {
		RankingDates dates = RankingPeriod.MONTH.containing(LocalDate.parse("2027-01-15"));

		assertThat(dates.startsAt()).isEqualTo(Instant.parse("2026-12-31T15:00:00Z"));
		assertThat(dates.endsAt()).isEqualTo(Instant.parse("2027-01-31T15:00:00Z"));
	}
}
