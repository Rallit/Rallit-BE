package com.rallit.domain.match.event;

import com.rallit.domain.match.enums.MatchApplicationExpireReason;

public interface MatchEvent {

	record ApplicationReceived(Long applicationId) implements MatchEvent {
	}

	record ApplicationAccepted(Long applicationId) implements MatchEvent {
	}

	record ApplicationRejected(Long applicationId) implements MatchEvent {
	}

	record ApplicationRejectionCanceled(Long applicationId) implements MatchEvent {
	}

	record PaymentConfirmed(Long applicationId) implements MatchEvent {
	}

	record ParticipationCanceled(Long applicationId) implements MatchEvent {
	}

	record ReportRejectedAfterMatchConfirmed(Long applicationId) implements MatchEvent {
	}

	record ApplicationExpired(Long applicationId, MatchApplicationExpireReason reason) implements MatchEvent {
	}

	record MatchConfirmed(Long matchId) implements MatchEvent {
	}

	record MatchCanceled(Long matchId) implements MatchEvent {
	}

	record MatchConfirmedAtFinalDeadline(Long matchId) implements MatchEvent {
	}

	record MatchCanceledAtFinalDeadline(Long matchId) implements MatchEvent {
	}

	record MatchCanceledWithoutParticipants(Long matchId) implements MatchEvent {
	}

	record ProposalReceived(Long proposalId) implements MatchEvent {
	}

	record ProposalAccepted(Long proposalId) implements MatchEvent {
	}

	record ProposalRejected(Long proposalId) implements MatchEvent {
	}

	record ProposalRejectionCanceled(Long proposalId) implements MatchEvent {
	}
}
