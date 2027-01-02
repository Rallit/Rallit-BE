package com.rallit.domain.match.entity;

import java.time.Instant;
import java.util.Optional;

import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchApplicationExpireReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.exception.MatchApplicationAcceptDuePassedException;
import com.rallit.domain.match.exception.MatchApplicationCancelClosedException;
import com.rallit.domain.match.exception.MatchApplicationNotCancelableException;
import com.rallit.domain.match.exception.MatchApplicationNotPendingException;
import com.rallit.domain.match.exception.MatchApplicationNotRejectedException;
import com.rallit.domain.match.exception.MatchApplicationPaymentDuePassedException;
import com.rallit.domain.match.exception.MatchApplicationPaymentInfoRequiredException;
import com.rallit.domain.match.exception.MatchApplicationPaymentNotAwaitingException;
import com.rallit.domain.match.exception.MatchApplicationPaymentNotPendingException;
import com.rallit.domain.match.exception.MatchApplicationPaymentNotReportedException;
import com.rallit.domain.match.exception.MatchApplicationPaymentRejectClosedException;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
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
@Table(name = "match_application")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MatchApplication extends BaseEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "match_id", nullable = false)
	private Match match;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "applicant_user_id", nullable = false)
	private User applicant;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private Gender applicantGender;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private MatchApplicationStatus status;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private MatchApplicationCancelReason cancelReason;

	@Enumerated(EnumType.STRING)
	@Column(length = 50)
	private MatchApplicationExpireReason expireReason;

	private Instant refundPolicyAgreedAt;

	@Column(nullable = false)
	private Instant acceptDueAt;

	private Instant proposedAt;

	private Instant acceptedAt;

	private Instant paymentDueAt;

	@Column(length = 20)
	private String payerName;

	@Column(length = 11)
	private String payerPhone;

	@Column(length = 20)
	private String depositorName;

	private Instant paymentAgreedAt;

	private Instant paymentReportedAt;

	private Instant paymentConfirmedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "payment_confirmed_by_user_id")
	private User paymentConfirmedBy;

	private Instant canceledAt;

	private Instant closedAt;

	private MatchApplication(Match match, User applicant, Instant refundPolicyAgreedAt, Instant acceptDueAt) {
		this.match = match;
		this.applicant = applicant;
		this.applicantGender = applicant.getGender();
		this.status = MatchApplicationStatus.PENDING;
		this.refundPolicyAgreedAt = refundPolicyAgreedAt;
		this.acceptDueAt = acceptDueAt;
	}

	public static MatchApplication create(Match match, User applicant, Instant refundPolicyAgreedAt,
			Instant acceptDueAt) {
		return new MatchApplication(match, applicant, refundPolicyAgreedAt, acceptDueAt);
	}

	public static MatchApplication createFrom(MatchProposal proposal) {
		return new MatchApplication(proposal.getMatch(), proposal.getRecipient(), null, proposal.getReplyDueAt());
	}

	public void accept(Instant acceptedAt, Instant paymentDueAt) {
		validateRespondable(acceptedAt);
		awaitPayment(acceptedAt, paymentDueAt);
	}

	public void acceptByProposal(MatchProposal proposal, Instant acceptedAt, Instant paymentDueAt) {
		validatePending();
		this.proposedAt = proposal.getCreatedAt();
		awaitPayment(acceptedAt, paymentDueAt);
	}

	private void awaitPayment(Instant acceptedAt, Instant paymentDueAt) {
		this.status = MatchApplicationStatus.PAYMENT_PENDING;
		this.acceptedAt = acceptedAt;
		this.paymentDueAt = paymentDueAt;
	}

	public void submitPaymentInfo(String payerName, String payerPhone, Instant agreedAt) {
		validatePaymentPending(agreedAt);
		this.payerName = payerName;
		this.payerPhone = payerPhone;
		this.depositorName = payerName;
		this.paymentAgreedAt = agreedAt;
	}

	public void changeDepositorName(String depositorName, Instant changedAt) {
		validatePaymentPending(changedAt);
		validatePaymentInfoSubmitted();
		this.depositorName = depositorName;
	}

	public void reportPayment(Instant reportedAt) {
		validatePaymentPending(reportedAt);
		validatePaymentInfoSubmitted();
		this.status = MatchApplicationStatus.PAYMENT_REPORTED;
		this.paymentReportedAt = reportedAt;
	}

	public void reportPaymentWithoutSeat(Instant reportedAt) {
		reportPayment(reportedAt);
		expire(MatchApplicationExpireReason.RECRUITMENT_FILLED_AFTER_REPORT, reportedAt);
	}

	private void validatePaymentPending(Instant now) {
		if (status != MatchApplicationStatus.PAYMENT_PENDING) {
			throw new MatchApplicationPaymentNotPendingException();
		}
		if (!now.isBefore(paymentDueAt)) {
			throw new MatchApplicationPaymentDuePassedException();
		}
	}

	private void validatePaymentInfoSubmitted() {
		if (paymentAgreedAt == null) {
			throw new MatchApplicationPaymentInfoRequiredException();
		}
	}

	public void confirmPayment(User confirmedBy, Instant confirmedAt) {
		if (!MatchApplicationStatus.AWAITING_PAYMENT.contains(status)) {
			throw new MatchApplicationPaymentNotAwaitingException();
		}
		if (status == MatchApplicationStatus.PAYMENT_PENDING && !confirmedAt.isBefore(paymentDueAt)) {
			throw new MatchApplicationPaymentDuePassedException();
		}
		this.status = MatchApplicationStatus.CONFIRMED;
		this.paymentConfirmedAt = confirmedAt;
		this.paymentConfirmedBy = confirmedBy;
	}

	public void rejectPaymentReport(Instant rejectedAt) {
		if (status != MatchApplicationStatus.PAYMENT_REPORTED) {
			throw new MatchApplicationPaymentNotReportedException();
		}
		if (!rejectedAt.isBefore(match.getCourtSlot().getStartsAt())) {
			throw new MatchApplicationPaymentRejectClosedException();
		}
		this.paymentReportedAt = null;
		if (match.getStatus() == MatchStatus.RECRUITING && rejectedAt.isBefore(paymentDueAt)) {
			this.status = MatchApplicationStatus.PAYMENT_PENDING;
			return;
		}
		expire(MatchApplicationExpireReason.PAYMENT_NOT_RECEIVED, rejectedAt);
	}

	public void reject(Instant rejectedAt) {
		validateRespondable(rejectedAt);
		this.status = MatchApplicationStatus.REJECTED;
		this.closedAt = rejectedAt;
	}

	public void cancelRejection(Instant canceledAt) {
		if (status != MatchApplicationStatus.REJECTED) {
			throw new MatchApplicationNotRejectedException();
		}
		if (!canceledAt.isBefore(acceptDueAt)) {
			throw new MatchApplicationAcceptDuePassedException();
		}
		this.status = MatchApplicationStatus.PENDING;
		this.closedAt = null;
	}

	public void expire(MatchApplicationExpireReason reason, Instant expiredAt) {
		if (!MatchApplicationStatus.UNCONFIRMED.contains(status)) {
			throw new MatchApplicationNotPendingException();
		}
		this.status = MatchApplicationStatus.EXPIRED;
		this.expireReason = reason;
		this.closedAt = expiredAt;
	}

	public Optional<MatchApplicationExpireReason> expireIfOverdue(Instant now) {
		return switch (status) {
			case PENDING -> expireIfOverdue(now, acceptDueAt, MatchApplicationExpireReason.ACCEPT_DUE_PASSED);
			case PAYMENT_PENDING -> expireIfOverdue(now, paymentDueAt, MatchApplicationExpireReason.PAYMENT_DUE_PASSED);
			case PAYMENT_REPORTED -> expireIfOverdue(now, match.getCourtSlot().getStartsAt(),
					MatchApplicationExpireReason.MATCH_STARTED);
			default -> Optional.empty();
		};
	}

	private Optional<MatchApplicationExpireReason> expireIfOverdue(Instant now, Instant dueAt,
			MatchApplicationExpireReason reason) {
		if (now.isBefore(dueAt)) {
			return Optional.empty();
		}
		expire(reason, dueAt);
		return Optional.of(reason);
	}

	public void cancel(MatchApplicationCancelReason cancelReason, Instant canceledAt) {
		if (status == MatchApplicationStatus.CANCELED) {
			return;
		}
		if (!MatchApplicationStatus.ACTIVE.contains(status)) {
			throw new MatchApplicationNotCancelableException(status);
		}
		if (!canceledAt.isBefore(match.getCourtSlot().getStartsAt())) {
			throw new MatchApplicationCancelClosedException();
		}
		this.status = MatchApplicationStatus.CANCELED;
		this.cancelReason = cancelReason;
		this.canceledAt = canceledAt;
		this.closedAt = canceledAt;
	}

	public boolean blocksAccepting(MatchProposal proposal) {
		return switch (status) {
			case PAYMENT_PENDING, PAYMENT_REPORTED, CONFIRMED -> true;
			case REJECTED -> !closedAt.isBefore(proposal.getCreatedAt());
			case PENDING, CANCELED, EXPIRED -> false;
		};
	}

	public boolean isParticipantOfCanceledMatch() {
		return cancelReason == MatchApplicationCancelReason.MATCH_CANCELED
				&& (paymentReportedAt != null || paymentConfirmedAt != null);
	}

	public void validatePending() {
		if (status != MatchApplicationStatus.PENDING) {
			throw new MatchApplicationNotPendingException();
		}
	}

	private void validateRespondable(Instant now) {
		validatePending();
		if (!now.isBefore(acceptDueAt)) {
			throw new MatchApplicationAcceptDuePassedException();
		}
	}
}
