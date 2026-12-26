package com.rallit.domain.notification.service;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchProposal;
import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.match.repository.MatchProposalRepository;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.notification.repository.ScheduledNotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class ProposalExpiry implements ScheduledNotification {

	private final ScheduledNotificationRepository due;
	private final MatchRepository matches;
	private final MatchProposalRepository proposals;
	private final NotificationWriter writer;
	private final Clock clock;

	@Override
	public NotificationType type() {
		return NotificationType.PROPOSAL_EXPIRED;
	}

	@Override
	public Map<String, Long> findDueMatchIdsByDedupeKey() {
		Map<String, Long> matchIds = new LinkedHashMap<>();
		due.findOverdueProposals(clock.instant()).forEach(proposal ->
				matchIds.put(Notification.dedupeKey(type(), proposal.getProposalId()), proposal.getMatchId()));
		return matchIds;
	}

	@Override
	@Transactional(timeout = TIMEOUT_SECONDS)
	public void send(Long matchId) {
		Match match = matches.findByIdForUpdate(matchId).orElseThrow();
		List<MatchProposal> waiting = proposals.findAllByMatchIdAndStatusForUpdate(matchId, MatchProposalStatus.PENDING);
		Instant now = clock.instant();
		Instant startsAt = match.getCourtSlot().getStartsAt();
		if (!now.isBefore(startsAt)) {
			return;
		}
		waiting.stream()
				.filter(proposal -> proposal.statusAt(now) == MatchProposalStatus.EXPIRED)
				.forEach(proposal -> writer.save(Notification.of(type(), match.getHost(), proposal,
						"보낸 제안의 답장 기한이 지났어요", MatchNotificationText.summary(match)), startsAt));
	}
}
