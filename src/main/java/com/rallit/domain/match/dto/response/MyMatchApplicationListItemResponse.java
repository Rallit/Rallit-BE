package com.rallit.domain.match.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.rallit.domain.court.dto.CourtThumbnailResponse;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.enums.MatchType;
import io.swagger.v3.oas.annotations.media.Schema;

public record MyMatchApplicationListItemResponse(Long applicationId, MatchApplicationStatus applicationStatus,
		MatchApplicationCancelReason cancelReason, Instant appliedAt,
		@Schema(description = "신청이 거절·취소·만료된 시각. 수락 기한이나 입금 기한이 지나 자동으로 만료됐으면 그 기한, "
				+ "확인 대기로 경기가 시작돼 만료됐으면 경기 시작 시각, 운영자가 입금 안 됨으로 처리해 만료됐으면 "
				+ "처리한 시각. 진행 중인 신청은 null", types = {"string", "null"})
		Instant closedAt,
		Long matchId, MatchStatus matchStatus,
		List<MatchType> matchTypes, Instant startsAt, Instant endsAt, String courtName, String courtAddress, String courtNumber,
		@Schema(description = "코트가 속한 자치구 이름. 자치구가 등록되지 않은 코트는 null", example = "마포구",
				types = {"string", "null"}) String areaName,
		@Schema(description = CourtThumbnailResponse.URL_DESCRIPTION + " 등록된 사진이 없으면 null입니다.",
				types = {"string", "null"}) String courtThumbnailUrl,
		@Schema(description = "호스트가 정한 1인 참가비(원). 수수료는 들어 있지 않습니다.", example = "20000")
		Integer participationFee,
		@Schema(description = "게스트가 낼 금액(원). 참가비에 수수료 1,000원을 더한 값입니다.", example = "21000")
		int paymentAmount,
		@Schema(description = "모집 NTRP 하한. 미설정이면 null", types = {"number", "null"}) BigDecimal minNtrp,
		@Schema(description = "모집 NTRP 상한. 미설정이면 null", types = {"number", "null"}) BigDecimal maxNtrp,
		int currentParticipantCount, int capacity,
		@Schema(description = "랭킹 매치 여부") boolean ranked,
		@Schema(description = "입금 기한. 입금 대기(PAYMENT_PENDING)·확인 대기(PAYMENT_REPORTED)일 때만 있고 그 밖에는 null",
				types = {"string", "null"}) Instant paymentDueAt) {

	public static MyMatchApplicationListItemResponse of(MatchApplication application, Map<Long, Long> occupiedSeatCounts) {
		Match match = application.getMatch();
		CourtSlot courtSlot = match.getCourtSlot();
		Court court = courtSlot.getCourt();
		String thumbnailUrl = court.getThumbnailImageKey() == null ? null : CourtThumbnailResponse.urlFor(court.getId());
		int currentParticipantCount = 1 + occupiedSeatCounts.getOrDefault(match.getId(), 0L).intValue();
		int capacity = 1 + match.getMaleRecruitCount() + match.getFemaleRecruitCount();
		return new MyMatchApplicationListItemResponse(application.getId(), application.getStatus(),
				application.getCancelReason(), application.getCreatedAt(), application.getClosedAt(),
				match.getId(), match.getStatus(), match.getMatchTypes().stream().sorted().toList(),
				courtSlot.getStartsAt(), courtSlot.getEndsAt(), court.getName(), court.getAddress(),
				courtSlot.getCourtNumber(), court.getArea() == null ? null : court.getArea().getName(), thumbnailUrl,
				match.getParticipationFee(), match.paymentAmount(), match.getMinNtrp(), match.getMaxNtrp(), currentParticipantCount, capacity,
				match.isRanked(),
				MatchApplicationStatus.AWAITING_PAYMENT.contains(application.getStatus())
						? application.getPaymentDueAt() : null);
	}
}
