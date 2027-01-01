package com.rallit.domain.match.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.user.dto.ProfileImageResponse;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.AgeGroup;
import com.rallit.domain.user.enums.Gender;
import io.swagger.v3.oas.annotations.media.Schema;

public record HostMatchApplicationListResponse(MatchInfo match, RecruitmentInfo recruitment,
		List<PendingApplicationInfo> pendingApplications, List<ParticipantInfo> participants) {

	public static HostMatchApplicationListResponse of(Match match, List<MatchApplication> activeApplications,
			YearMonth currentMonth, Instant now) {
		List<MatchApplication> occupying = activeApplications.stream()
				.filter(application -> MatchApplicationStatus.SEAT_OCCUPYING.contains(application.getStatus())
						|| application.isParticipantOfCanceledMatch())
				.toList();
		List<MatchApplication> accepted = activeApplications.stream()
				.filter(application -> MatchApplicationStatus.AWAITING_PAYMENT.contains(application.getStatus())
						|| occupying.contains(application))
				.toList();
		List<PendingApplicationInfo> pendingApplications = activeApplications.stream()
				.filter(application -> application.getStatus() == MatchApplicationStatus.PENDING)
				.map(application -> PendingApplicationInfo.from(application, currentMonth))
				.toList();
		List<ParticipantInfo> participants = Stream.concat(
				Stream.of(ParticipantInfo.host(match.getHost(), currentMonth)),
				accepted.stream().map(application -> ParticipantInfo.applicant(application, currentMonth))).toList();
		return new HostMatchApplicationListResponse(MatchInfo.from(match),
				RecruitmentInfo.of(match, occupying, pendingApplications.size(), now), pendingApplications, participants);
	}

	private static String profileImageUrlOf(User user) {
		return user.getProfileImageKey() == null ? null : ProfileImageResponse.urlFor(user.getId());
	}

	public record MatchInfo(Long matchId, MatchStatus status, List<MatchType> matchTypes, Instant startsAt,
			Instant endsAt, Instant recruitmentDeadline, Integer participationFee, String courtName,
			@Schema(description = "코트 번호", example = "3") String courtNumber,
			@Schema(description = "매치 취소 정보. 취소된 매치(status CANCELED)일 때만 있고 그 밖에는 null입니다.")
			MatchCancellationInfo cancellation) {

		private static MatchInfo from(Match match) {
			CourtSlot courtSlot = match.getCourtSlot();
			return new MatchInfo(match.getId(), match.getStatus(), match.getMatchTypes().stream().sorted().toList(),
					courtSlot.getStartsAt(), courtSlot.getEndsAt(), match.getRecruitmentDeadline(),
					match.getParticipationFee(), courtSlot.getCourt().getName(), courtSlot.getCourtNumber(),
					MatchCancellationInfo.from(match));
		}
	}

	public record RecruitmentInfo(
			@Schema(description = "모집 현황 분모(전체 인원)", example = "4") int capacity,
			@Schema(description = "모집 현황 분자(현재 인원)", example = "2") int currentParticipantCount,
			@Schema(description = "새 신청 수", example = "3") int pendingCount,
			@Schema(description = "남성 자리") SeatInfo male,
			@Schema(description = "여성 자리") SeatInfo female,
			@Schema(description = "모든 자리가 찼는지 여부") boolean recruitmentFilled,
			@Schema(description = "인원 미달 후속 조치 화면(MCH-02-06)을 보여 줄지 여부. 모집 중이고 경기 시작 24시간 전부터 모집 마감(2시간 전) 전까지 "
					+ "자리가 남았고 후속 조치를 아직 고르지 않았으면 true입니다.") boolean underCapacityFollowUpRequired) {

		private static RecruitmentInfo of(Match match, List<MatchApplication> occupying, int pendingCount, Instant now) {
			SeatInfo male = SeatInfo.of(match.getMaleRecruitCount(), occupying, Gender.MALE);
			SeatInfo female = SeatInfo.of(match.getFemaleRecruitCount(), occupying, Gender.FEMALE);
			return new RecruitmentInfo(1 + male.recruitCount() + female.recruitCount(),
					1 + occupying.size(), pendingCount, male, female,
					male.remainingCount() == 0 && female.remainingCount() == 0,
					match.requiresUnderCapacityFollowUp(male.occupiedCount(), female.occupiedCount(), now));
		}
	}

	public record SeatInfo(@Schema(description = "모집 인원") int recruitCount,
			@Schema(description = "자리를 잡은 인원(확인 대기·참가 확정). 입금 대기는 세지 않습니다.") int occupiedCount,
			@Schema(description = "남은 자리") int remainingCount) {

		private static SeatInfo of(int recruitCount, List<MatchApplication> occupying, Gender gender) {
			int occupiedCount = (int) occupying.stream()
					.filter(application -> application.getApplicantGender() == gender)
					.count();
			return new SeatInfo(recruitCount, occupiedCount, Math.max(0, recruitCount - occupiedCount));
		}
	}

	public record UserInfo(Long userId, String nickname,
			@Schema(description = ProfileImageResponse.URL_DESCRIPTION + " 등록된 사진이 없으면 null입니다.",
					types = {"string", "null"}) String profileImageUrl,
			Gender gender, BigDecimal ntrp, AgeGroup ageGroup,
			@Schema(description = "만 구력(년). 1년 미만은 0, 시작 연월이 없으면 null",
					types = {"integer", "null"}) Integer experienceYears) {

		static UserInfo of(User user, Gender gender, YearMonth currentMonth) {
			return new UserInfo(user.getId(), user.getNickname(), profileImageUrlOf(user), gender, user.getNtrp(),
					user.getAgeGroup(), user.experienceYears(currentMonth));
		}
	}

	public record PendingApplicationInfo(Long applicationId, Instant appliedAt, UserInfo applicant) {

		private static PendingApplicationInfo from(MatchApplication application, YearMonth currentMonth) {
			return new PendingApplicationInfo(application.getId(), application.getCreatedAt(),
					UserInfo.of(application.getApplicant(), application.getApplicantGender(), currentMonth));
		}
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record ParticipantInfo(
			@Schema(description = "호스트 본인이면 true. 이때 applicationId, status 등 신청 필드는 없습니다.") boolean host,
			Long applicationId,
			@Schema(description = "PAYMENT_PENDING 입금 대기, PAYMENT_REPORTED 확인 대기, CONFIRMED 참가 확정. "
					+ "취소된 매치에서는 취소 시점에 자리를 잡은 신청자(확인 대기·참가 확정)가 CANCELED로 표시됩니다.",
					allowableValues = {"PAYMENT_PENDING", "PAYMENT_REPORTED", "CONFIRMED", "CANCELED"})
			MatchApplicationStatus status,
			Instant acceptedAt,
			@Schema(description = "입금 기한. 입금 대기·확인 대기일 때만 있습니다.") Instant paymentDueAt,
			UserInfo user) {

		private static ParticipantInfo host(User host, YearMonth currentMonth) {
			return new ParticipantInfo(true, null, null, null, null,
					UserInfo.of(host, host.getGender(), currentMonth));
		}

		private static ParticipantInfo applicant(MatchApplication application, YearMonth currentMonth) {
			return new ParticipantInfo(false, application.getId(), application.getStatus(),
					application.getAcceptedAt(),
					MatchApplicationStatus.AWAITING_PAYMENT.contains(application.getStatus())
							? application.getPaymentDueAt() : null,
					UserInfo.of(application.getApplicant(), application.getApplicantGender(), currentMonth));
		}
	}
}
