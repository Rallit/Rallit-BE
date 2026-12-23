package com.rallit.domain.match.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.match.enums.MatchCancelReason;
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
	private Integer participationFee;

	@Column(nullable = false)
	private Instant recruitmentDeadline;

	private Instant confirmedAt;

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
			Instant recruitmentDeadline, Set<AgeGroup> preferredAgeGroups, boolean sameGenderOnly) {
		validateNtrpRange(minNtrp, maxNtrp);
		this.courtSlot = courtSlot;
		this.host = host;
		this.status = MatchStatus.RECRUITING;
		this.maleRecruitCount = maleRecruitCount;
		this.femaleRecruitCount = femaleRecruitCount;
		this.minNtrp = minNtrp;
		this.maxNtrp = maxNtrp;
		this.sameGenderOnly = sameGenderOnly;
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

	public void cancel(MatchCancelReason reason, String detail, Instant canceledAt) {
		if (status != MatchStatus.RECRUITING) {
			throw new GeneralException(MatchErrorStatus.MATCH_NOT_RECRUITING);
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
