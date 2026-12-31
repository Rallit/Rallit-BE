package com.rallit.domain.match.dto.response;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

public record HeadToHeadResponse(
		@Schema(description = "내가 이긴 매치 수", example = "1") long myWins,
		@Schema(description = "비긴 매치 수", example = "0") long draws,
		@Schema(description = "내가 진 매치 수", example = "1") long myLosses) {

	public static HeadToHeadResponse from(List<Long> gameDifferences) {
		return new HeadToHeadResponse(
				gameDifferences.stream().filter(difference -> difference > 0).count(),
				gameDifferences.stream().filter(difference -> difference == 0).count(),
				gameDifferences.stream().filter(difference -> difference < 0).count());
	}
}
