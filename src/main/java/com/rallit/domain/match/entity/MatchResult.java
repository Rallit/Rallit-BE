package com.rallit.domain.match.entity;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import com.rallit.domain.match.enums.MatchResultVoidReason;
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
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "match_result")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MatchResult extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "match_id", nullable = false, unique = true)
	private Match match;

	@Column(nullable = false)
	private Instant confirmedAt;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private MatchResultVoidReason voidReason;

	@ElementCollection
	@CollectionTable(name = "match_result_player", joinColumns = @JoinColumn(name = "match_result_id"))
	@MapKeyColumn(name = "user_id")
	private Map<Long, MatchPlayerResult> players = new HashMap<>();

	public MatchResult(Match match, Map<Long, MatchPlayerResult> players) {
		this.match = match;
		this.confirmedAt = match.resultConfirmAt();
		this.voidReason = players.isEmpty() ? MatchResultVoidReason.NO_GAMES : null;
		this.players.putAll(players);
	}

	public boolean isVoid() {
		return voidReason != null;
	}

	public void voidByReports() {
		this.voidReason = MatchResultVoidReason.REPORTED;
		this.players.clear();
	}
}
