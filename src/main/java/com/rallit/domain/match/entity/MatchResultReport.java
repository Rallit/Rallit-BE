package com.rallit.domain.match.entity;

import com.rallit.domain.match.enums.MatchResultReportReason;
import com.rallit.domain.match.exception.MatchResultErrorStatus;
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
@Table(name = "match_result_report")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MatchResultReport extends BaseEntity {

	private static final int MIN_DETAIL_LENGTH = 10;

	private static final int MAX_DETAIL_LENGTH = 100;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "match_id", nullable = false)
	private Match match;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "reporter_user_id", nullable = false)
	private User reporter;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private MatchResultReportReason reason;

	@Column(length = 100)
	private String detail;

	private MatchResultReport(Match match, User reporter, MatchResultReportReason reason, String detail) {
		this.match = match;
		this.reporter = reporter;
		this.reason = reason;
		this.detail = detail;
	}

	public static MatchResultReport create(Match match, User reporter, MatchResultReportReason reason, String detail) {
		if (reason != MatchResultReportReason.OTHER) {
			return new MatchResultReport(match, reporter, reason, null);
		}
		String stripped = detail == null ? "" : detail.strip();
		if (stripped.length() < MIN_DETAIL_LENGTH || stripped.length() > MAX_DETAIL_LENGTH) {
			throw new GeneralException(MatchResultErrorStatus.REPORT_DETAIL_REQUIRED);
		}
		return new MatchResultReport(match, reporter, reason, stripped);
	}

	public static int requiredCount(int participantCount) {
		return Math.ceilDiv(participantCount * 3, 4);
	}
}
