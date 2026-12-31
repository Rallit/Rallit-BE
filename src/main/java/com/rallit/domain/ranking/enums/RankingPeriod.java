package com.rallit.domain.ranking.enums;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

import com.rallit.domain.ranking.model.RankingDates;

public enum RankingPeriod {
	WEEK,
	MONTH;

	public RankingDates containing(LocalDate date) {
		return switch (this) {
			case WEEK -> new RankingDates(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
					date.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)));
			case MONTH -> new RankingDates(date.withDayOfMonth(1), date.with(TemporalAdjusters.lastDayOfMonth()));
		};
	}

	public RankingDates before(LocalDate date) {
		return containing(containing(date).startDate().minusDays(1));
	}
}
