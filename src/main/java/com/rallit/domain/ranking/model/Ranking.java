package com.rallit.domain.ranking.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import com.rallit.domain.ranking.enums.RankingSort;

public class Ranking {

	private final List<RankedPlayer> players;

	public Ranking(List<PlayerScore> scores, RankingSort sort) {
		List<PlayerScore> sorted = scores.stream()
				.sorted(Comparator.comparingLong(sort::amountOf).reversed()
						.thenComparing(Comparator.comparingLong(PlayerScore::points).reversed())
						.thenComparing(PlayerScore::lastConfirmedAt)
						.thenComparing(PlayerScore::userId))
				.toList();
		List<RankedPlayer> ranked = new ArrayList<>(sorted.size());
		for (PlayerScore score : sorted) {
			boolean tied = !ranked.isEmpty()
					&& sort.amountOf(ranked.getLast().score()) == sort.amountOf(score);
			ranked.add(new RankedPlayer(tied ? ranked.getLast().rank() : ranked.size() + 1, score));
		}
		this.players = List.copyOf(ranked);
	}

	public List<RankedPlayer> players() {
		return players;
	}

	public Optional<RankedPlayer> find(Long userId) {
		return players.stream().filter(player -> player.userId().equals(userId)).findFirst();
	}

	public List<RankedPlayer> near(Long userId) {
		return IntStream.range(0, players.size())
				.filter(index -> players.get(index).userId().equals(userId))
				.mapToObj(index -> players.subList(Math.max(0, index - 1), Math.min(players.size(), index + 2)))
				.findFirst()
				.orElse(List.of());
	}

	public Integer changeTo(RankedPlayer later) {
		return find(later.userId()).map(earlier -> earlier.rank() - later.rank()).orElse(null);
	}

	public Long pointsToNextRank(RankedPlayer player) {
		return players.stream()
				.map(other -> other.score().points())
				.filter(points -> points > player.score().points())
				.min(Comparator.naturalOrder())
				.map(points -> points - player.score().points())
				.orElse(null);
	}
}
