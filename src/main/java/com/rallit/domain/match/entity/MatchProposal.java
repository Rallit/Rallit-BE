package com.rallit.domain.match.entity;

import java.time.Instant;

import com.rallit.domain.match.enums.MatchProposalStatus;
import com.rallit.domain.user.entity.User;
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

	public void expire(Instant now) {
		this.status = MatchProposalStatus.EXPIRED;
		if (now.isBefore(replyDueAt)) {
			this.replyDueAt = now;
		}
	}
}
