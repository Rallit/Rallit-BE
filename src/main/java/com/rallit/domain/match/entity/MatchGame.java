package com.rallit.domain.match.entity;

import java.util.HashMap;
import java.util.Map;

import com.rallit.domain.match.enums.MatchGameOutcome;
import com.rallit.domain.user.entity.User;
import com.rallit.global.entity.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "match_game")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MatchGame extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "match_id", nullable = false)
	private Match match;

	@ElementCollection
	@CollectionTable(name = "match_game_player", joinColumns = @JoinColumn(name = "match_game_id"))
	@MapKeyColumn(name = "user_id")
	@Enumerated(EnumType.STRING)
	@Column(name = "outcome", nullable = false, length = 30)
	private Map<Long, MatchGameOutcome> players = new HashMap<>();

	private Integer winnerScore;

	private Integer loserScore;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "modified_by_user_id", nullable = false)
	private User modifiedBy;

	@Version
	@Column(nullable = false)
	private Long version;

	public MatchGame(Match match, Map<Long, MatchGameOutcome> players, Integer winnerScore, Integer loserScore,
			User recordedBy) {
		this.match = match;
		edit(players, winnerScore, loserScore, recordedBy);
	}

	public boolean isModifiedSince(long version) {
		return this.version != version;
	}

	public void edit(Map<Long, MatchGameOutcome> players, Integer winnerScore, Integer loserScore, User modifiedBy) {
		this.players.keySet().retainAll(players.keySet());
		this.players.putAll(players);
		this.winnerScore = winnerScore;
		this.loserScore = loserScore;
		this.modifiedBy = modifiedBy;
	}
}
