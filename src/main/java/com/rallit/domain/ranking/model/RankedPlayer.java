package com.rallit.domain.ranking.model;

public record RankedPlayer(int rank, PlayerScore score) {

	public Long userId() {
		return score.userId();
	}
}
