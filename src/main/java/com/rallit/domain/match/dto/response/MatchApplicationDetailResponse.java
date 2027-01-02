package com.rallit.domain.match.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchApplicationCancelReason;
import com.rallit.domain.match.enums.MatchApplicationExpireReason;
import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.enums.MatchStatus;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.user.dto.ProfileImageResponse;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.Gender;
import com.rallit.global.config.PaymentAccountProperties;
import io.swagger.v3.oas.annotations.media.Schema;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MatchApplicationDetailResponse(Long applicationId, MatchApplicationStatus status,
		Instant appliedAt,
		@Schema(description = "신청할 때 환불 정책에 동의한 시각. 경기 제안을 수락해 생긴 신청에는 없습니다.")
		Instant refundPolicyAgreedAt,
		@Schema(description = "경기 제안을 받은 시각. 제안을 수락해 참가한 신청에만 있습니다. "
				+ "직접 신청했고 호스트가 수락한 신청에는 없습니다.")
		Instant proposedAt,
		Instant acceptedAt,
		@Schema(description = "운영자가 입금을 확인해 참가 확정된 시각. 참가 확정 전에는 없습니다.") Instant paymentConfirmedAt,
		MatchInfo match, HostInfo host, PaymentInfo payment, List<ParticipantInfo> participants,
		CancellationInfo cancellation,
		@Schema(description = "만료 정보. 만료(EXPIRED)된 신청에만 있습니다.") ExpirationInfo expiration) {

	public static MatchApplicationDetailResponse of(MatchApplication application,
			List<MatchApplication> confirmedApplications, Boolean seatAvailable,
			PaymentAccountProperties paymentAccount) {
		Match match = application.getMatch();
		MatchApplicationStatus status = application.getStatus();
		return new MatchApplicationDetailResponse(application.getId(), status, application.getCreatedAt(),
				application.getRefundPolicyAgreedAt(), application.getProposedAt(), application.getAcceptedAt(),
				application.getPaymentConfirmedAt(),
				MatchInfo.from(match), HostInfo.from(match.getHost()),
				MatchApplicationStatus.AWAITING_PAYMENT.contains(status)
						? PaymentInfo.of(application, seatAvailable, paymentAccount) : null,
				status == MatchApplicationStatus.CONFIRMED ? participants(match.getHost(), confirmedApplications) : null,
				status == MatchApplicationStatus.CANCELED ? CancellationInfo.from(application) : null,
				status == MatchApplicationStatus.EXPIRED ? ExpirationInfo.from(application) : null);
	}

	private static List<ParticipantInfo> participants(User host, List<MatchApplication> confirmedApplications) {
		return Stream.concat(Stream.of(ParticipantInfo.host(host)),
				confirmedApplications.stream().map(ParticipantInfo::applicant)).toList();
	}

	private static String profileImageUrlOf(User user) {
		return user.getProfileImageKey() == null ? null : ProfileImageResponse.urlFor(user.getId());
	}

	public record MatchInfo(Long matchId, MatchStatus status, List<MatchType> matchTypes, Instant startsAt,
			Instant endsAt,
			@Schema(description = "호스트가 정한 1인 참가비(원). 수수료는 들어 있지 않습니다.", example = "20000")
			Integer participationFee,
			@Schema(description = "게스트가 낼 금액(원). 참가비에 수수료 1,000원을 더한 값입니다.", example = "21000")
			int paymentAmount,
			Instant recruitmentDeadline,
			Integer maleRecruitCount, Integer femaleRecruitCount, CourtInfo court,
			@Schema(description = "호스트가 매치를 취소했을 때의 취소 정보. 취소된 매치가 아니면 null입니다.")
			MatchCancellationInfo cancellation) {

		private static MatchInfo from(Match match) {
			CourtSlot courtSlot = match.getCourtSlot();
			return new MatchInfo(match.getId(), match.getStatus(), match.getMatchTypes().stream().sorted().toList(),
					courtSlot.getStartsAt(), courtSlot.getEndsAt(), match.getParticipationFee(), match.paymentAmount(),
					match.getRecruitmentDeadline(), match.getMaleRecruitCount(), match.getFemaleRecruitCount(),
					CourtInfo.from(courtSlot), MatchCancellationInfo.from(match));
		}
	}

	public record CourtInfo(Long courtId, String name, String address, BigDecimal latitude, BigDecimal longitude,
			String courtNumber) {

		private static CourtInfo from(CourtSlot courtSlot) {
			Court court = courtSlot.getCourt();
			return new CourtInfo(court.getId(), court.getName(), court.getAddress(), court.getLatitude(),
					court.getLongitude(), courtSlot.getCourtNumber());
		}
	}

	public record HostInfo(Long userId, String nickname,
			@Schema(description = ProfileImageResponse.URL_DESCRIPTION + " 등록된 사진이 없으면 null입니다.",
					types = {"string", "null"}) String profileImageUrl, BigDecimal ntrp) {

		private static HostInfo from(User host) {
			return new HostInfo(host.getId(), host.getNickname(), profileImageUrlOf(host), host.getNtrp());
		}
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record PaymentInfo(
			@Schema(description = "보낼 금액(원). 참가비에 수수료 1,000원을 더한 값입니다.", example = "21000") Integer amount,
			@Schema(description = "입금 기한. 이 시각 전에 [입금했어요]를 눌러야 합니다.") Instant paymentDueAt,
			@Schema(description = "결제 화면(MCH-03-07)에서 입력한 신청자 이름. 입력 전에는 없습니다.", example = "홍길동")
			String payerName,
			@Schema(description = "결제 화면에서 입력한 휴대폰 번호. 입력 전에는 없습니다.", example = "01012345678")
			String payerPhone,
			@Schema(description = "입금자명. 처음에는 신청자 이름이고 입금 안내 화면에서 바꿀 수 있습니다. "
					+ "송금할 때 통장에 표시되는 이름과 같아야 운영자가 입금을 확인할 수 있습니다.", example = "홍길동")
			String depositorName,
			@Schema(description = "받는 은행", example = "카카오뱅크") String bankName,
			@Schema(description = "받는 계좌번호", example = "3333-01-1234567") String accountNumber,
			@Schema(description = "예금주", example = "랠릿") String accountHolder,
			@Schema(description = "[입금했어요]를 누른 시각. 확인 대기(PAYMENT_REPORTED)일 때만 있습니다.")
			Instant paymentReportedAt,
			@Schema(description = "지금 [입금했어요]를 누르면 자리를 잡을 수 있는지. 입금 대기(PAYMENT_PENDING)일 때만 있습니다. "
					+ "false면 자리가 찬 상태라 송금하지 않도록 안내해야 합니다. "
					+ "조회한 뒤에도 자리가 찰 수 있으므로 최종 결과는 [입금했어요] 응답의 status로 확인합니다.")
			Boolean seatAvailable) {

		private static PaymentInfo of(MatchApplication application, Boolean seatAvailable,
				PaymentAccountProperties account) {
			return new PaymentInfo(application.getMatch().paymentAmount(), application.getPaymentDueAt(),
					application.getPayerName(), application.getPayerPhone(), application.getDepositorName(),
					account.bankName(), account.accountNumber(), account.accountHolder(),
					application.getPaymentReportedAt(), seatAvailable);
		}
	}

	public record ParticipantInfo(Long userId, String nickname,
			@Schema(description = ProfileImageResponse.URL_DESCRIPTION + " 등록된 사진이 없으면 null입니다.",
					types = {"string", "null"}) String profileImageUrl, Gender gender,
			BigDecimal ntrp, boolean host) {

		private static ParticipantInfo host(User host) {
			return new ParticipantInfo(host.getId(), host.getNickname(), profileImageUrlOf(host), host.getGender(),
					host.getNtrp(), true);
		}

		private static ParticipantInfo applicant(MatchApplication application) {
			User applicant = application.getApplicant();
			return new ParticipantInfo(applicant.getId(), applicant.getNickname(), profileImageUrlOf(applicant),
					application.getApplicantGender(), applicant.getNtrp(), false);
		}
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record CancellationInfo(MatchApplicationCancelReason reason, Instant canceledAt) {

		private static CancellationInfo from(MatchApplication application) {
			return new CancellationInfo(application.getCancelReason(), application.getCanceledAt());
		}
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record ExpirationInfo(
			@Schema(description = "만료 사유. ACCEPT_DUE_PASSED: 호스트가 기한 안에 수락하지 않음, "
					+ "PAYMENT_DUE_PASSED: 입금 기한이 지남, PAYMENT_NOT_RECEIVED: 운영자가 입금 안 됨으로 처리함, "
					+ "MATCH_STARTED: 입금 확인 중에 경기가 시작됨, RECRUITMENT_FILLED: 모집 인원이 다 참, "
					+ "RECRUITMENT_FILLED_AFTER_REPORT: [입금했어요]를 눌렀지만 자리가 먼저 참, "
					+ "CONFIRMED_WITH_CURRENT_PLAYERS: 호스트가 현재 인원으로 진행하기로 함")
			MatchApplicationExpireReason reason,
			@Schema(description = "만료된 시각. 수락 기한이나 입금 기한이 지나 만료됐으면 그 기한, "
					+ "입금 확인 중에 경기가 시작돼 만료됐으면 경기 시작 시각입니다.")
			Instant expiredAt,
			@Schema(description = "[입금했어요]를 누른 시각. 누르지 않았거나 운영자가 입금 안 됨으로 처리했으면 없습니다.")
			Instant paymentReportedAt) {

		private static ExpirationInfo from(MatchApplication application) {
			return new ExpirationInfo(application.getExpireReason(), application.getClosedAt(),
					application.getPaymentReportedAt());
		}
	}
}
