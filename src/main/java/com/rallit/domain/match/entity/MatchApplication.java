package com.rallit.domain.match.entity;

import java.time.Instant;

import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.exception.MatchApplicationCancelClosedException;
import com.rallit.domain.match.exception.MatchApplicationErrorStatus;
import com.rallit.domain.match.exception.MatchApplicationNotCancelableException;
import com.rallit.domain.match.exception.MatchApplicationNotPendingException;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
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

	@Column(nullable = false)
	private Instant refundPolicyAgreedAt;

	private Instant acceptedAt;

	private Instant paymentDueAt;

	private Instant canceledAt;

	private Instant closedAt;

	private MatchApplication(Match match, User applicant, Instant refundPolicyAgreedAt) {
		this.match = match;
		this.applicant = applicant;
		this.applicantGender = applicant.getGender();
		this.status = MatchApplicationStatus.PENDING;
		this.refundPolicyAgreedAt = refundPolicyAgreedAt;
	}

	public static MatchApplication create(Match match, User applicant, Instant refundPolicyAgreedAt) {
		return new MatchApplication(match, applicant, refundPolicyAgreedAt);
	}

	public void accept(Instant acceptedAt) {
		validatePending();
		this.status = MatchApplicationStatus.CONFIRMED;
		this.acceptedAt = acceptedAt;
	}

	public void reject(Instant rejectedAt) {
		validatePending();
		this.status = MatchApplicationStatus.REJECTED;
		this.closedAt = rejectedAt;
	}

	public void cancelRejection() {
		if (status != MatchApplicationStatus.REJECTED) {
			throw new GeneralException(MatchApplicationErrorStatus.APPLICATION_NOT_REJECTED);
		}
		this.status = MatchApplicationStatus.PENDING;
		this.closedAt = null;
	}

	public void expire(Instant expiredAt) {
		validatePending();
		this.status = MatchApplicationStatus.EXPIRED;
		this.closedAt = expiredAt;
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

	public boolean isParticipantOfCanceledMatch() {
		return cancelReason == MatchApplicationCancelReason.MATCH_CANCELED && acceptedAt != null;
	}

	public void validatePending() {
		if (status != MatchApplicationStatus.PENDING) {
			throw new MatchApplicationNotPendingException();
		}
	}
}
