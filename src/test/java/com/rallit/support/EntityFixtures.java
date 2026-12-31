package com.rallit.support;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Set;

import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.entity.CourtSlot;
import com.rallit.domain.match.entity.Match;
import com.rallit.domain.match.entity.MatchApplication;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.region.entity.Area;
import com.rallit.domain.user.entity.OnboardingProfile;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.AgeGroup;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.enums.PreferredMatchType;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import jakarta.persistence.EntityManager;

public final class EntityFixtures {

	public static final Instant MATCH_STARTS_AT = Instant.parse("2026-11-14T05:00:00Z");

	public static final YearMonth TENNIS_STARTED_ON = YearMonth.of(2023, 3);

	private EntityFixtures() {
	}

	public static User user(EntityManager entityManager, String nickname, Gender gender) {
		Area area = entityManager.createQuery("select a from Area a where a.code = '11440'", Area.class)
				.getSingleResult();
		User user = User.signUp();
		user.completeOnboarding(new OnboardingProfile(nickname, gender, AgeGroup.TWENTIES,
				TENNIS_STARTED_ON, new BigDecimal("3.0"), false,
				Set.of(PreferredMatchType.SINGLES), Set.of(area), Set.of(PreferredTimeSlot.WEEKEND_MORNING)));
		return user;
	}

	public static Court court() {
		return Court.builder()
				.name("장충테니스장")
				.address("서울특별시 중구 동호로 241")
				.latitude(new BigDecimal("37.558651"))
				.longitude(new BigDecimal("127.004377"))
				.build();
	}

	public static CourtSlot courtSlot(Court court, User registrant, String courtNumber, Instant startsAt) {
		return CourtSlot.builder()
				.court(court)
				.registrant(registrant)
				.courtNumber(courtNumber)
				.startsAt(startsAt)
				.endsAt(startsAt.plus(Duration.ofHours(2)))
				.build();
	}

	public static Match match(CourtSlot courtSlot, User host) {
		return Match.builder()
				.courtSlot(courtSlot)
				.host(host)
				.matchTypes(Set.of(MatchType.MIXED_DOUBLES))
				.maleRecruitCount(1)
				.femaleRecruitCount(2)
				.minNtrp(new BigDecimal("2.5"))
				.maxNtrp(new BigDecimal("3.5"))
				.participationFee(3500)
				.recruitmentDeadline(MATCH_STARTS_AT.minus(Duration.ofDays(1)))
				.preferredAgeGroups(Set.of(AgeGroup.TWENTIES, AgeGroup.THIRTIES))
				.build();
	}

	public static MatchApplication matchApplication(Match match, User applicant) {
		return MatchApplication.create(match, applicant, MATCH_STARTS_AT.minus(Duration.ofDays(3)),
				match.getCourtSlot().getStartsAt().minus(Duration.ofHours(2)));
	}

	public static void confirm(MatchApplication application, Instant confirmedAt) {
		application.accept(confirmedAt, confirmedAt.plus(Duration.ofHours(1)));
		application.confirmPayment(null, confirmedAt);
	}
}
