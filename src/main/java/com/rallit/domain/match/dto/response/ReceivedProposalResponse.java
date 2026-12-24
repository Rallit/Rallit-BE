package com.rallit.domain.match.dto.response;

import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Stream;

import com.rallit.domain.match.dto.response.HostMatchApplicationListResponse.UserInfo;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.user.dto.ProfileImageResponse;
import com.rallit.domain.user.entity.User;
import io.swagger.v3.oas.annotations.media.Schema;

public record ReceivedProposalResponse(Long proposalId,
		@Schema(description = MatchProposalResponse.STATUS_DESCRIPTION) MatchProposalStatus proposalStatus,
		@Schema(description = "한 줄 메시지. 없으면 null", example = "캔볼 포함입니다",
				types = {"string", "null"}) String message,
		@Schema(description = "답장 기한. 남은 시간은 이 값으로 계산합니다.") Instant replyDueAt,
		@Schema(description = "제안한 회원. 매치의 호스트입니다.") UserInfo proposer,
		MatchListItemResponse match,
		@Schema(description = "랭킹 매치 여부") boolean ranked,
		@Schema(description = "참가자. 호스트가 맨 앞이고 결제 대기와 참가 확정 회원이 이어집니다. "
				+ "인원수는 `match.currentParticipantCount`와 같습니다.") List<Participant> participants) {

	public static ReceivedProposalResponse from(MatchProposal proposal, List<User> participants, YearMonth currentMonth,
			Instant now) {
		var match = proposal.getMatch();
		var host = match.getHost();
		return new ReceivedProposalResponse(proposal.getId(), proposal.statusAt(now), proposal.getMessage(),
				proposal.getReplyDueAt(), UserInfo.of(host, host.getGender(), currentMonth),
				MatchListItemResponse.from(match, participants.size()), match.isRanked(),
				Stream.concat(Stream.of(host), participants.stream()).map(Participant::from).toList());
	}

	@Schema(name = "ProposalParticipant")
	public record Participant(Long userId,
			@Schema(description = ProfileImageResponse.URL_DESCRIPTION + " 등록된 사진이 없으면 null입니다.",
					types = {"string", "null"}) String profileImageUrl) {

		private static Participant from(User user) {
			return new Participant(user.getId(),
					user.getProfileImageKey() == null ? null : ProfileImageResponse.urlFor(user.getId()));
		}
	}
}
