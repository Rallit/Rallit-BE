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
		@Enumerated(EnumType.STRING) @Column(nullable = false, length = 30) MatchOutcome outcome,
		Integer points) {
}
