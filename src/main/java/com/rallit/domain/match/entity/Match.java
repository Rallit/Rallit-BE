package com.rallit.domain.match.entity;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.match.enums.MatchCancelReason;
import com.rallit.domain.match.enums.MatchConfirmationType;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.match.exception.InvalidMatchNtrpException;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.domain.user.entity.Ntrp;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.AgeGroup;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.entity.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

@Getter
@Entity
@Table(name = "match")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Match extends BaseEntity {

	private static final int SERVICE_FEE = 1_000;

	public static final Duration RESULT_CONFIRM_PERIOD = Duration.ofHours(72);

	private static final Duration RESULT_REPORT_PERIOD = Duration.ofDays(7);

	private static final Duration UNDER_CAPACITY_FOLLOW_UP_BEFORE_START = Duration.ofHours(24);

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "court_slot_id", nullable = false, unique = true)
	private CourtSlot courtSlot;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "host_user_id", nullable = false)
	private User host;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private MatchStatus status;

	@Column(nullable = false)
	private Integer maleRecruitCount;

	@Column(nullable = false)
	private Integer femaleRecruitCount;

	@Column(precision = 2, scale = 1)
	private BigDecimal minNtrp;

	@Column(precision = 2, scale = 1)
	private BigDecimal maxNtrp;

	@Column(nullable = false)
	private boolean sameGenderOnly;

	@Column(nullable = false)
	private boolean ranked;

	@Column(nullable = false)
	private Integer participationFee;

	@Column(nullable = false)
	private Instant recruitmentDeadline;

	private Instant recruitmentExtendedAt;

	private Instant confirmedAt;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private MatchConfirmationType confirmationType;

	private Instant completedAt;

	private Instant canceledAt;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private MatchCancelReason cancelReason;

	@Column(length = 100)
	private String cancelReasonDetail;

	@ElementCollection
	@CollectionTable(name = "match_preferred_age_group", joinColumns = @JoinColumn(name = "match_id"))
	@Enumerated(EnumType.STRING)
	@Column(name = "age_group", nullable = false, length = 30)
	private Set<AgeGroup> preferredAgeGroups = new HashSet<>();

	@BatchSize(size = 100)
	@ElementCollection
	@CollectionTable(name = "match_match_type", joinColumns = @JoinColumn(name = "match_id"))
	@Enumerated(EnumType.STRING)
	@Column(name = "match_type", nullable = false, length = 30)
	private Set<MatchType> matchTypes = new HashSet<>();

	@Builder
	private Match(CourtSlot courtSlot, User host, Set<MatchType> matchTypes, Integer maleRecruitCount,
			Integer femaleRecruitCount, BigDecimal minNtrp, BigDecimal maxNtrp, Integer participationFee,
			Instant recruitmentDeadline, Set<AgeGroup> preferredAgeGroups, boolean sameGenderOnly, boolean ranked) {
		validateNtrpRange(minNtrp, maxNtrp);
		this.courtSlot = courtSlot;
		this.host = host;
		this.status = MatchStatus.RECRUITING;
		this.maleRecruitCount = maleRecruitCount;
		this.femaleRecruitCount = femaleRecruitCount;
		this.minNtrp = minNtrp;
		this.maxNtrp = maxNtrp;
		this.sameGenderOnly = sameGenderOnly;
		this.ranked = ranked;
		this.participationFee = participationFee;
		this.recruitmentDeadline = recruitmentDeadline;
		if (preferredAgeGroups != null) {
			this.preferredAgeGroups.addAll(preferredAgeGroups);
		}
		if (matchTypes != null) {
			this.matchTypes.addAll(matchTypes);
		}
	}

	public static void validateNtrpRange(BigDecimal min, BigDecimal max) {
		if ((min != null && !Ntrp.isSupported(min)) || (max != null && !Ntrp.isSupported(max))
				|| (min != null && max != null && min.compareTo(max) > 0)) {
			throw new InvalidMatchNtrpException();
		}
	}

	public boolean requiresUnderCapacityFollowUp(int maleOccupiedCount, int femaleOccupiedCount, Instant now) {
		Instant startsAt = courtSlot.getStartsAt();
		return status == MatchStatus.RECRUITING && recruitmentExtendedAt == null
				&& hasOpenSeat(maleOccupiedCount, femaleOccupiedCount)
				&& !now.isBefore(startsAt.minus(UNDER_CAPACITY_FOLLOW_UP_BEFORE_START)) && now.isBefore(recruitmentDeadline);
	}

	public int paymentAmount() {
		return participationFee + SERVICE_FEE;
	}

	public boolean isVisibleToEveryone(Instant now) {
		return status == MatchStatus.RECRUITING && now.isBefore(courtSlot.getStartsAt());
	}

	public Instant resultConfirmAt() {
		return courtSlot.getEndsAt().plus(RESULT_CONFIRM_PERIOD);
	}

	public Instant resultReportClosesAt() {
		return resultConfirmAt().plus(RESULT_REPORT_PERIOD);
	}

	public boolean hasEnded(Instant now) {
		return !now.isBefore(courtSlot.getEndsAt());
	}

	public boolean isResultInputOpen(Instant now) {
		return hasEnded(now) && now.isBefore(resultConfirmAt());
	}

	public boolean isResultReportOpen(Instant now) {
		return !now.isBefore(resultConfirmAt()) && now.isBefore(resultReportClosesAt());
	}

	public boolean hasOpenSeat(int maleOccupiedCount, int femaleOccupiedCount) {
		return maleOccupiedCount < maleRecruitCount || femaleOccupiedCount < femaleRecruitCount;
	}

	public boolean confirmIfFilled(int maleOccupiedCount, int femaleOccupiedCount, Instant confirmedAt) {
		if (status != MatchStatus.RECRUITING || hasOpenSeat(maleOccupiedCount, femaleOccupiedCount)) {
			return false;
		}
		this.status = MatchStatus.CONFIRMED;
		this.confirmedAt = confirmedAt;
		this.confirmationType = MatchConfirmationType.FILLED;
		return true;
	}

	public void reopenIfFilled() {
		if (status != MatchStatus.CONFIRMED || confirmationType != MatchConfirmationType.FILLED) {
			return;
		}
		reopen();
	}

	public void reopen() {
		this.status = MatchStatus.RECRUITING;
		this.confirmedAt = null;
		this.confirmationType = null;
	}

	public void extendRecruitment(int maleOccupiedCount, int femaleOccupiedCount, Instant extendedAt) {
		validateUnderCapacityFollowUp(maleOccupiedCount, femaleOccupiedCount, extendedAt);
		this.recruitmentExtendedAt = extendedAt;
	}

	public void confirmWithCurrentPlayers(int maleOccupiedCount, int femaleOccupiedCount, Instant confirmedAt) {
		validateUnderCapacityFollowUp(maleOccupiedCount, femaleOccupiedCount, confirmedAt);
		confirmCurrentPlayers(maleOccupiedCount + femaleOccupiedCount, confirmedAt);
	}

	public void confirmAtFinalDeadline(int occupiedCount, Instant confirmedAt) {
		if (status != MatchStatus.RECRUITING) {
			throw new GeneralException(MatchErrorStatus.MATCH_NOT_RECRUITING);
		}
		confirmCurrentPlayers(occupiedCount, confirmedAt);
	}

	public void cancelWithoutParticipants(Instant canceledAt) {
		if (status != MatchStatus.RECRUITING && status != MatchStatus.CONFIRMED) {
			throw new GeneralException(MatchErrorStatus.MATCH_NOT_CANCELABLE);
		}
		this.status = MatchStatus.CANCELED;
		this.cancelReason = MatchCancelReason.NOT_ENOUGH_PLAYERS;
		this.cancelReasonDetail = null;
		this.canceledAt = canceledAt;
	}

	public void completeIfEnded(Instant now) {
		if (status != MatchStatus.CONFIRMED || !hasEnded(now)) {
			return;
		}
		this.status = MatchStatus.COMPLETED;
		this.completedAt = courtSlot.getEndsAt();
	}

	private void confirmCurrentPlayers(int occupiedCount, Instant confirmedAt) {
		if (occupiedCount == 0) {
			throw new GeneralException(MatchErrorStatus.MATCH_NO_PARTICIPANTS);
		}
		this.status = MatchStatus.CONFIRMED;
		this.confirmedAt = confirmedAt;
		this.confirmationType = MatchConfirmationType.CURRENT_PLAYERS;
	}

	private void validateUnderCapacityFollowUp(int maleOccupiedCount, int femaleOccupiedCount, Instant now) {
		if (status != MatchStatus.RECRUITING) {
			throw new GeneralException(MatchErrorStatus.MATCH_NOT_RECRUITING);
		}
		if (!now.isBefore(recruitmentDeadline)) {
			throw new GeneralException(MatchErrorStatus.MATCH_RECRUITMENT_CLOSED);
		}
		if (!requiresUnderCapacityFollowUp(maleOccupiedCount, femaleOccupiedCount, now)) {
			throw new GeneralException(MatchErrorStatus.MATCH_NOT_UNDER_CAPACITY);
		}
	}

	public void cancel(MatchCancelReason reason, String detail, Instant canceledAt) {
		if (status != MatchStatus.RECRUITING && status != MatchStatus.CONFIRMED) {
			throw new GeneralException(MatchErrorStatus.MATCH_NOT_CANCELABLE);
		}
		if (!canceledAt.isBefore(courtSlot.getStartsAt())) {
			throw new GeneralException(MatchErrorStatus.MATCH_CANCEL_CLOSED);
		}
		String reasonDetail = reason == MatchCancelReason.OTHER && detail != null ? detail.strip() : null;
		if (reason == MatchCancelReason.OTHER && (reasonDetail == null || reasonDetail.isEmpty())) {
			throw new GeneralException(MatchErrorStatus.MATCH_CANCEL_DETAIL_REQUIRED);
		}
		this.status = MatchStatus.CANCELED;
		this.cancelReason = reason;
		this.cancelReasonDetail = reasonDetail;
		this.canceledAt = canceledAt;
	}
}
