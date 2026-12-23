package com.rallit.domain.user.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.rallit.domain.region.entity.Area;
import com.rallit.domain.user.enums.AgeGroup;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.enums.PreferredMatchType;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class UserTest {
  @ParameterizedTest
  @CsvSource({
      "2024-11, 2026-10, 1",
      "2024-10, 2026-10, 2",
      "2024-12, 2025-11, 0",
      "2025-11, 2026-11, 1",
      "2026-10, 2026-10, 0"
  })
  void countsCompletedYearsSinceTennisStartMonth(YearMonth startedOn, YearMonth currentMonth, int expected) {
    User user = User.signUp();
    user.completeOnboarding(new OnboardingProfile("테니스친구", Gender.FEMALE, AgeGroup.TWENTIES, startedOn,
        BigDecimal.valueOf(3), false, Set.of(PreferredMatchType.SINGLES), Set.of(mock(Area.class)),
        Set.of(PreferredTimeSlot.WEEKEND_MORNING)));

    assertThat(user.getTennisStartedOn()).isEqualTo(startedOn);
    assertThat(user.experienceYears(currentMonth)).isEqualTo(expected);
  }

  @Test
  void hasNoExperienceYearsWithoutTennisStartMonth() {
    assertThat(User.signUp().experienceYears(YearMonth.of(2026, 10))).isNull();
  }

  @Test
  void replacesMatchPreferencesAndProposalSettingAfterOnboarding() {
    User user = User.signUp();
    Area area = mock(Area.class);
    user.completeOnboarding(new OnboardingProfile("테니스친구", Gender.FEMALE, AgeGroup.TWENTIES,
        YearMonth.of(2024, 11), BigDecimal.valueOf(3), false, null, null, null));
    assertThat(user.isProposalEnabled()).isTrue();

    user.updateMatchPreferences(new MatchPreferences(true, Set.of(PreferredMatchType.DOUBLES),
        Set.of(area), Set.of(PreferredTimeSlot.WEEKDAY_AFTERNOON)));
    user.changeProposalEnabled(false);

    assertThat(user.isSameGenderOnly()).isTrue();
    assertThat(user.getPreferredMatchTypes()).containsExactly(PreferredMatchType.DOUBLES);
    assertThat(user.getActivityAreas()).containsExactly(area);
    assertThat(user.getPreferredTimeSlots()).containsExactly(PreferredTimeSlot.WEEKDAY_AFTERNOON);
    assertThat(user.isProposalEnabled()).isFalse();

    user.updateMatchPreferences(new MatchPreferences(false, null, null, null));

    assertThat(user.isSameGenderOnly()).isFalse();
    assertThat(user.getPreferredMatchTypes()).isEmpty();
    assertThat(user.getActivityAreas()).isEmpty();
    assertThat(user.getPreferredTimeSlots()).isEmpty();
  }

  @Test
  void receivesProposalsOnlyWithSettingOnAndTimeSlotsAndMatchTypesFilled() {
    User user = User.signUp();
    assertThat(user.canReceiveProposals()).isFalse();
    user.completeOnboarding(new OnboardingProfile("테니스친구", Gender.FEMALE, AgeGroup.TWENTIES,
        YearMonth.of(2024, 11), BigDecimal.valueOf(3), false, null, null, null));
    assertThat(user.canReceiveProposals()).isFalse();
    var types = Set.of(PreferredMatchType.DOUBLES);
    var slots = Set.of(PreferredTimeSlot.WEEKDAY_AFTERNOON);

    user.updateMatchPreferences(new MatchPreferences(false, types, null, slots));
    assertThat(user.canReceiveProposals()).isTrue();

    user.changeProposalEnabled(false);
    assertThat(user.canReceiveProposals()).isFalse();
    user.changeProposalEnabled(true);
    assertThat(user.canReceiveProposals()).isTrue();

    user.updateMatchPreferences(new MatchPreferences(false, types, null, null));
    assertThat(user.canReceiveProposals()).isFalse();
    user.updateMatchPreferences(new MatchPreferences(false, null, null, slots));
    assertThat(user.canReceiveProposals()).isFalse();
  }

  @Test
  void keepsProfileSettingsClosedUntilOnboardingCompletes() {
    User user = User.signUp();

    assertThatThrownBy(() -> user.updateMatchPreferences(
        new MatchPreferences(false, null, null, null)))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> user.changeProposalEnabled(true))
        .isInstanceOf(IllegalStateException.class);
  }
}
