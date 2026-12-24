package com.rallit.domain.match.dto.response;

import java.time.Instant;

import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchProposalStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record MatchProposalResponse(Long proposalId, Long matchId, MatchProposalStatus proposalStatus,
		@Schema(description = "답장 기한. 보낸 뒤 24시간과 경기 시작 1시간 전 중 이른 시각입니다.") Instant replyDueAt) {

	public static MatchProposalResponse from(MatchProposal proposal) {
		return new MatchProposalResponse(proposal.getId(), proposal.getMatch().getId(), proposal.getStatus(),
				proposal.getReplyDueAt());
	}
}
