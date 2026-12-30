package com.rallit.domain.ranking.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import com.rallit.global.config.TimeConfig;

public record RankingDates(LocalDate startDate, LocalDate endDate) {

	public Instant startsAt() {
		return startOf(startDate);
	}

	public Instant endsAt() {
		return startOf(endDate.plusDays(1));
	}

	public int remainingDays(LocalDate today) {
		return (int) ChronoUnit.DAYS.between(today, endDate);
	}

	public static Instant startOf(LocalDate date) {
		return date.atStartOfDay(TimeConfig.SERVICE_ZONE).toInstant();
	}
}
