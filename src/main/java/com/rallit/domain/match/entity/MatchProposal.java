package com.rallit.domain.match.entity;

import java.time.Instant;

import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.match.exception.MatchProposalErrorStatus;
import com.rallit.domain.user.entity.User;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "match_proposal")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MatchProposal extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "match_id", nullable = false)
	private Match match;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "recipient_user_id", nullable = false)
	private User recipient;

	@Column(length = 100)
	private String message;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private MatchProposalStatus status;

	@Column(nullable = false)
	private Instant replyDueAt;

	private Instant respondedAt;

	private MatchProposal(Match match, User recipient, String message, Instant replyDueAt) {
		this.match = match;
		this.recipient = recipient;
		this.message = message;
		this.status = MatchProposalStatus.PENDING;
		this.replyDueAt = replyDueAt;
	}

	public static MatchProposal create(Match match, User recipient, String message, Instant replyDueAt) {
		return new MatchProposal(match, recipient, message, replyDueAt);
	}

	public MatchProposalStatus statusAt(Instant now) {
		return status == MatchProposalStatus.PENDING && !now.isBefore(replyDueAt) ? MatchProposalStatus.EXPIRED : status;
	}

	public boolean isAnswered() {
		return status == MatchProposalStatus.ACCEPTED || status == MatchProposalStatus.REJECTED;
	}

	public void accept(Instant now) {
		reply(MatchProposalStatus.ACCEPTED, now);
	}

	public void reject(Instant now) {
		reply(MatchProposalStatus.REJECTED, now);
	}

	private void reply(MatchProposalStatus reply, Instant now) {
		MatchProposalStatus current = statusAt(now);
		if (current == MatchProposalStatus.EXPIRED) {
			throw new GeneralException(MatchProposalErrorStatus.PROPOSAL_EXPIRED);
		}
		if (current != MatchProposalStatus.PENDING) {
			throw new GeneralException(MatchProposalErrorStatus.PROPOSAL_NOT_PENDING);
		}
		this.status = reply;
		this.respondedAt = now;
	}

	public void cancelRejection(Instant now) {
		if (status != MatchProposalStatus.REJECTED) {
			throw new GeneralException(MatchProposalErrorStatus.PROPOSAL_NOT_REJECTED);
		}
		if (!now.isBefore(replyDueAt)) {
			throw new GeneralException(MatchProposalErrorStatus.PROPOSAL_EXPIRED);
		}
		this.status = MatchProposalStatus.PENDING;
		this.respondedAt = null;
	}

	public void expire(Instant now) {
		this.status = MatchProposalStatus.EXPIRED;
		if (now.isBefore(replyDueAt)) {
			this.replyDueAt = now;
		}
	}
}
