package com.rallit.domain.match.entity;

import com.rallit.domain.match.enums.MatchOutcome;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Embeddable
public record MatchPlayerResult(
		@Column(nullable = false) Integer wins,
		@Column(nullable = false) Integer losses,
		@Enumerated(EnumType.STRING) @Column(length = 30) MatchOutcome outcome,
		Integer points) {

	public static MatchPlayerResult notRecorded(boolean ranked) {
		return new MatchPlayerResult(0, 0, null, ranked ? 0 : null);
	}
}
