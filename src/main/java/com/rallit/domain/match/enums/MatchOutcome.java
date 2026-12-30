package com.rallit.domain.match.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MatchOutcome {
	WIN(4),
	DRAW(2),
	LOSS(1),
	FORFEIT(-3),
	ATTENDED(1),
	NO_SHOW(-3);

	private final int points;
}
