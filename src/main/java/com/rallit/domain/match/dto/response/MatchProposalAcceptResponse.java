package com.rallit.domain.match.dto.response;

import java.time.Instant;

import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchProposalStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record MatchProposalAcceptResponse(Long proposalId, Long matchId,
		@Schema(description = MatchProposalResponse.STATUS_DESCRIPTION) MatchProposalStatus proposalStatus,
		@Schema(description = "수락해서 생긴 참가 신청 ID. 신청 상세와 결제 화면에서 씁니다.") Long applicationId,
		@Schema(description = "수락한 직후에는 항상 `PAYMENT_PENDING`(입금 대기)입니다.")
		MatchApplicationStatus applicationStatus,
		@Schema(description = "입금 기한. 수락한 뒤 24시간과 경기 시작 1시간 전 중 이른 시각입니다.") Instant paymentDueAt) {

	public static MatchProposalAcceptResponse of(MatchProposal proposal, MatchApplication application) {
		return new MatchProposalAcceptResponse(proposal.getId(), proposal.getMatch().getId(), proposal.getStatus(),
				application.getId(), application.getStatus(), application.getPaymentDueAt());
	}
}
