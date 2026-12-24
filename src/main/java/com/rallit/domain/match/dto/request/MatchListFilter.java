package com.rallit.domain.match.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.rallit.domain.match.enums.MatchType;
import org.springframework.util.StringUtils;

public record MatchListFilter(Set<LocalDate> dates, LocalTime startTimeFrom, Integer endMinuteOfDay,
		Set<MatchType> matchTypes, Set<String> areaCodes, BigDecimal minNtrp, BigDecimal maxNtrp,
		boolean sameGenderOnly, boolean applicableOnly, boolean rankedOnly) {

	public static MatchListFilter of(List<String> dates, String startTimeFrom, String startTimeTo,
			List<MatchType> matchTypes, List<String> areaCodes, BigDecimal minNtrp, BigDecimal maxNtrp,
			boolean sameGenderOnly, boolean applicableOnly, boolean rankedOnly) {
		return new MatchListFilter(
				dates == null ? Set.of() : dates.stream().map(MatchDate::parse).collect(Collectors.toSet()),
				StringUtils.hasLength(startTimeFrom) ? LocalTime.parse(startTimeFrom) : LocalTime.MIDNIGHT,
				StringUtils.hasLength(startTimeTo) ? MatchTime.endMinuteOfDay(startTimeTo) : null,
				matchTypes == null ? Set.of() : Set.copyOf(matchTypes),
				areaCodes == null ? Set.of() : Set.copyOf(areaCodes), minNtrp, maxNtrp, sameGenderOnly, applicableOnly,
				rankedOnly);
	}
}
