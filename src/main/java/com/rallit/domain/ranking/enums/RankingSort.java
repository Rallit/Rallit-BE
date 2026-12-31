package com.rallit.domain.ranking.enums;

import java.util.function.ToLongFunction;

import com.rallit.domain.ranking.model.PlayerScore;

public enum RankingSort {
	POINTS(PlayerScore::points),
	MATCHES(PlayerScore::matchCount);

	private final ToLongFunction<PlayerScore> amount;

	RankingSort(ToLongFunction<PlayerScore> amount) {
		this.amount = amount;
	}

	public long amountOf(PlayerScore score) {
		return amount.applyAsLong(score);
	}
}
