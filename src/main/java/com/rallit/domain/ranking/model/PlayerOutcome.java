package com.rallit.domain.ranking.model;

import java.util.List;

import com.rallit.domain.match.enums.MatchOutcome;

public record PlayerOutcome(Long userId, MatchOutcome outcome) {

	public static int countLeadingWins(List<PlayerOutcome> latestFirst) {
		return (int) latestFirst.stream().takeWhile(played -> played.outcome() == MatchOutcome.WIN).count();
	}
}
