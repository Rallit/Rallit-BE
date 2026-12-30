package com.rallit.domain.ranking.model;

import java.time.Instant;

public record PlayerScore(Long userId, long points, long wins, long draws, long losses, long matchCount,
		Instant lastConfirmedAt) {

	public Integer winRate() {
		long decided = wins + losses;
		return decided == 0 ? null : (int) Math.round(wins * 100.0 / decided);
	}
}
