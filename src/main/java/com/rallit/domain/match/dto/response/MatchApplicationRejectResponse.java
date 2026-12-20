package com.rallit.domain.match.dto.response;

import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;

public record MatchApplicationRejectResponse(Long applicationId, MatchApplicationStatus status) {

	public static MatchApplicationRejectResponse from(MatchApplication application) {
		return new MatchApplicationRejectResponse(application.getId(), application.getStatus());
	}
}
