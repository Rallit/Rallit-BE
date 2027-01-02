package com.rallit.domain.match.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Stream;

import com.rallit.domain.court.dto.CourtThumbnailResponse;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.user.dto.ProfileImageResponse;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.AgeGroup;
import com.rallit.domain.user.enums.Gender;
import com.rallit.global.apiPayload.code.BaseErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;

public record MatchDetailResponse(Long matchId, MatchStatus matchStatus, List<MatchType> matchTypes,
		Instant startsAt, Instant endsAt,
		@Schema(description = "호스트가 정한 1인 참가비(원). 수수료는 들어 있지 않습니다.", example = "20000")
		Integer participationFee,
		@Schema(description = "게스트가 낼 금액(원). 참가비에 수수료 1,000원을 더한 값입니다.", example = "21000")
		int paymentAmount,
		@Schema(description = "모집 NTRP 하한. 미설정이면 null", types = {"number", "null"}) BigDecimal minNtrp,
		@Schema(description = "모집 NTRP 상한. 미설정이면 null", types = {"number", "null"}) BigDecimal maxNtrp,
		@Schema(description = "호스트와 자리를 잡은 인원(확인 대기·참가 확정)을 합한 수. 입금 대기 인원은 세지 않습니다.")
		long currentParticipantCount, int capacity,
		@Schema(description = "호스트와 같은 성별만 모집하는지 여부") boolean sameGenderOnly,
		@Schema(description = "호스트 성별이자 모집하는 성별. `sameGenderOnly`가 false이면 null입니다.",
				types = {"string", "null"}) Gender hostGender,
		@Schema(description = "랭킹 매치 여부") boolean ranked,
		Instant recruitmentDeadline,
		@Schema(description = "모집 중이고 모집 마감과 최종 마감(경기 시작 2시간 전)이 모두 지나지 않았는지 여부. "
				+ "확정되거나 취소된 매치는 마감 전이어도 false입니다.") boolean recruitmentOpen,
		@Schema(description = "조회 시점에 현재 로그인 회원이 신청 가능한지 여부") boolean canApply,
		@Schema(description = "신청 가능하면 null. 신청 불가 사유는 MATCH_RECRUITMENT_CLOSED, HOST_NOT_ALLOWED, "
				+ "GENDER_NOT_RECRUITED, RECRUITMENT_FULL, APPLICATION_DUPLICATED, APPLICATION_REJECTED 중 하나입니다. "
				+ "확정·취소됐거나 경기가 시작된 매치는 MATCH_RECRUITMENT_CLOSED입니다.",
				types = {"string", "null"}) String applicationBlockReason,
		@Schema(description = "현재 로그인 회원의 진행 중인 신청 상태. PENDING 수락 대기, PAYMENT_PENDING 입금 대기, "
				+ "PAYMENT_REPORTED 확인 대기, CONFIRMED 참가 확정. 신청하지 않았거나 거절, 취소, 만료된 신청만 있으면 null입니다.",
				types = {"string", "null"},
				allowableValues = {"PENDING", "PAYMENT_PENDING", "PAYMENT_REPORTED", "CONFIRMED"})
		MatchApplicationStatus myApplicationStatus,
		Integer maleRecruitCount, Integer femaleRecruitCount,
		List<AgeGroup> preferredAgeGroups, CourtInfo court, HostInfo host,
		@Schema(description = "호스트와 자리를 잡은 회원(확인 대기·참가 확정). 호스트가 맨 앞이고 나머지는 신청한 순서입니다. "
				+ "인원수는 `currentParticipantCount`와 같습니다.")
		List<MatchParticipantInfo> participants) {

	public static MatchDetailResponse from(Match match, List<MatchApplication> seatedApplications, boolean recruitmentOpen,
			BaseErrorCode blockReason, MatchApplicationStatus myApplicationStatus, YearMonth currentMonth) {
		var card = MatchListItemResponse.from(match, seatedApplications.size());
		var slot = match.getCourtSlot();
		var court = slot.getCourt();
		var host = match.getHost();
		return new MatchDetailResponse(card.matchId(), card.matchStatus(), card.matchTypes(), card.startsAt(), card.endsAt(),
				card.participationFee(), card.paymentAmount(), card.minNtrp(), card.maxNtrp(), card.currentParticipantCount(), card.capacity(),
				card.sameGenderOnly(), card.hostGender(), card.ranked(),
				match.getRecruitmentDeadline(), recruitmentOpen,
				blockReason == null, blockReason == null ? null : blockReason.getReason().getCode(),
				myApplicationStatus,
				match.getMaleRecruitCount(), match.getFemaleRecruitCount(),
				match.getPreferredAgeGroups().stream().sorted().toList(),
				new CourtInfo(court.getId(), court.getName(), court.getAddress(), slot.getCourtNumber(),
						court.getLatitude(), court.getLongitude(), card.courtThumbnailUrl(), court.getKakaoPlaceId()),
				new HostInfo(host.getId(), host.getNickname(), host.experienceYears(currentMonth),
						profileImageUrlOf(host)),
				Stream.concat(Stream.of(MatchParticipantInfo.of(host, true, currentMonth)),
						seatedApplications.stream().map(application ->
								MatchParticipantInfo.of(application.getApplicant(), false, currentMonth))).toList());
	}

	private static String profileImageUrlOf(User user) {
		return user.getProfileImageKey() == null ? null : ProfileImageResponse.urlFor(user.getId());
	}

	public record CourtInfo(Long courtId, String name, String address, String courtNumber, BigDecimal latitude,
			BigDecimal longitude,
			@Schema(description = CourtThumbnailResponse.URL_DESCRIPTION + " 등록된 사진이 없으면 null입니다.",
					types = {"string", "null"}) String thumbnailUrl,
			@Schema(description = "카카오 장소 ID. 카카오 지도에서 코트 위치를 표시할 때 사용합니다. "
					+ "카카오 장소와 연결되지 않은 코트는 null입니다.", example = "8152837",
					types = {"string", "null"}) String kakaoPlaceId) {
	}

	public record HostInfo(Long userId, String nickname,
			@Schema(description = "만 구력(년). 1년 미만은 0, 시작 연월이 없으면 null",
					types = {"integer", "null"}) Integer experienceYears,
			@Schema(description = ProfileImageResponse.URL_DESCRIPTION + " 등록된 사진이 없으면 null입니다.",
					types = {"string", "null"}) String profileImageUrl) {
	}

	public record MatchParticipantInfo(Long userId, String nickname,
			@Schema(description = ProfileImageResponse.URL_DESCRIPTION + " 등록된 사진이 없으면 null입니다.",
					types = {"string", "null"}) String profileImageUrl,
			@Schema(description = "만 구력(년). 1년 미만은 0, 시작 연월이 없으면 null",
					types = {"integer", "null"}) Integer experienceYears,
			@Schema(description = "NTRP. 4.0은 4.0 이상(4.0+)을 뜻합니다.", example = "3.0") BigDecimal ntrp,
			@Schema(description = "호스트 여부") boolean host) {

		private static MatchParticipantInfo of(User user, boolean host, YearMonth currentMonth) {
			return new MatchParticipantInfo(user.getId(), user.getNickname(), profileImageUrlOf(user),
					user.experienceYears(currentMonth), user.getNtrp(), host);
		}
	}
}
