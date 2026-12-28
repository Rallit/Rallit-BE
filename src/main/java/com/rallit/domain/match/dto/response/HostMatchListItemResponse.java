package com.rallit.domain.match.dto.response;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.rallit.domain.match.entity.Match;
import com.rallit.global.apiPayload.code.BaseErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;

public record HostMatchListItemResponse(@JsonUnwrapped MatchListItemResponse match,
		@JsonUnwrapped ProposalAvailability proposalAvailability) {

	public static HostMatchListItemResponse from(Match match, long occupiedSeats) {
		return new HostMatchListItemResponse(MatchListItemResponse.from(match, occupiedSeats), null);
	}

	public static HostMatchListItemResponse forProposal(Match match, long occupiedSeats, BaseErrorCode blockReason) {
		return new HostMatchListItemResponse(MatchListItemResponse.from(match, occupiedSeats),
				new ProposalAvailability(blockReason == null ? null : blockReason.getReason().getCode()));
	}

	public record ProposalAvailability(
			@Schema(description = "`recipientUserId`를 보낸 요청에만 있습니다. 그 회원에게 이 매치로 제안할 수 있으면 null이고, "
					+ "제안할 수 없으면 지금 제안 보내기를 요청했을 때 받을 오류 코드입니다. RECIPIENT_NOT_ACCEPTING_PROPOSALS, "
					+ "GENDER_NOT_RECRUITED, RECIPIENT_ALREADY_APPLIED, RECRUITMENT_FULL, PROPOSAL_REJECTED, "
					+ "PROPOSAL_DUPLICATED 중 하나입니다.",
					types = {"string", "null"}) String proposalBlockReason) {
	}
}
