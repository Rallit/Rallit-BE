package com.rallit.domain.match.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.rallit.domain.court.dto.CourtThumbnailResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.user.enums.Gender;
import io.swagger.v3.oas.annotations.media.Schema;

public record MatchListItemResponse(Long matchId, MatchStatus matchStatus, List<MatchType> matchTypes,
		Instant startsAt, Instant endsAt, String courtName,
		@Schema(description = "코트가 속한 자치구 코드. 자치구가 등록되지 않은 코트는 null", example = "11440",
				types = {"string", "null"}) String areaCode,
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
		@Schema(description = "호스트와 자리를 잡은 인원(확인 대기·참가 확정)을 합한 수. 입금 대기 인원은 세지 않습니다.")
		long currentParticipantCount,
		@Schema(description = "호스트 1명과 남녀 모집 정원을 합한 수") int capacity,
		@Schema(description = "호스트와 같은 성별만 모집하는지 여부") boolean sameGenderOnly,
		@Schema(description = "호스트 성별이자 모집하는 성별. `sameGenderOnly`가 false이면 null입니다.",
				types = {"string", "null"}) Gender hostGender,
		@Schema(description = "랭킹 매치 여부") boolean ranked) {

	public static MatchListItemResponse from(Match match, long occupiedSeats) {
		var slot = match.getCourtSlot();
		var court = slot.getCourt();
		var area = court.getArea();
		String thumbnailUrl = court.getThumbnailImageKey() == null ? null : CourtThumbnailResponse.urlFor(court.getId());
		return new MatchListItemResponse(match.getId(), match.getStatus(), match.getMatchTypes().stream().sorted().toList(),
				slot.getStartsAt(), slot.getEndsAt(),
				court.getName(), area == null ? null : area.getCode(), area == null ? null : area.getName(),
				thumbnailUrl, match.getParticipationFee(), match.paymentAmount(), match.getMinNtrp(), match.getMaxNtrp(),
				1 + occupiedSeats, 1 + match.getMaleRecruitCount() + match.getFemaleRecruitCount(),
				match.isSameGenderOnly(), match.isSameGenderOnly() ? match.getHost().getGender() : null,
				match.isRanked());
	}
}
