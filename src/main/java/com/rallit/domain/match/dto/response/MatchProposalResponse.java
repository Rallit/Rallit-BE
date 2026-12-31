package com.rallit.domain.match.dto.response;

import java.time.Instant;

import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchProposalStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record MatchProposalResponse(Long proposalId, Long matchId,
		@Schema(description = MatchProposalResponse.STATUS_DESCRIPTION) MatchProposalStatus proposalStatus,
		@Schema(description = "답장 기한. 보낸 뒤 24시간과 경기 시작 2시간 전 중 이른 시각입니다.") Instant replyDueAt) {

	static final String STATUS_DESCRIPTION = "`PENDING` 응답 대기, `ACCEPTED` 수락, `REJECTED` 거절, `EXPIRED` 기한 만료. "
			+ "매치가 취소되거나 확정되어 응답할 수 없게 된 제안도 `EXPIRED`입니다. "
			+ "제안받은 회원이 같은 매치에 직접 신청했으면, 호스트가 그 신청을 수락할 때 `ACCEPTED`, 거절할 때 `EXPIRED`가 됩니다.";

	public static MatchProposalResponse from(MatchProposal proposal) {
		return new MatchProposalResponse(proposal.getId(), proposal.getMatch().getId(), proposal.getStatus(),
				proposal.getReplyDueAt());
	}
}
