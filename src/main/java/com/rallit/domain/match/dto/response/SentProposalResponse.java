package com.rallit.domain.match.dto.response;

import java.time.Instant;
import java.time.YearMonth;

import com.rallit.domain.match.dto.response.HostMatchApplicationListResponse.UserInfo;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchProposalStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record SentProposalResponse(Long proposalId,
		@Schema(description = MatchProposalResponse.STATUS_DESCRIPTION) MatchProposalStatus proposalStatus,
		@Schema(description = "한 줄 메시지. 없으면 null", example = "캔볼 포함입니다",
				types = {"string", "null"}) String message,
		@Schema(description = "답장 기한") Instant replyDueAt,
		@Schema(description = "제안받은 회원") UserInfo recipient,
		MatchListItemResponse match,
		@Schema(description = "랭킹 매치 여부") boolean ranked) {

	public static SentProposalResponse from(MatchProposal proposal, long occupiedSeats, YearMonth currentMonth,
			Instant now) {
		var match = proposal.getMatch();
		var recipient = proposal.getRecipient();
		return new SentProposalResponse(proposal.getId(), proposal.statusAt(now), proposal.getMessage(),
				proposal.getReplyDueAt(), UserInfo.of(recipient, recipient.getGender(), currentMonth),
				MatchListItemResponse.from(match, occupiedSeats), match.isRanked());
	}
}
