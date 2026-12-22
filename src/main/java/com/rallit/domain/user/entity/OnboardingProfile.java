package com.rallit.domain.user.entity;

import com.rallit.domain.region.entity.Area;
import com.rallit.domain.user.enums.*;
import com.rallit.domain.user.exception.OnboardingProfileValidationException;
import com.rallit.domain.user.exception.OnboardingProfileValidationException.Reason;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Set;

public record OnboardingProfile(
    String nickname,
    Gender gender,
    AgeGroup ageGroup,
    YearMonth tennisStartedOn,
    BigDecimal ntrp,
    boolean sameGenderOnly,
    Set<PreferredMatchType> preferredMatchTypes,
    Set<Area> activityAreas,
    Set<PreferredTimeSlot> preferredTimeSlots) {

  public static final String NICKNAME_PATTERN = "[가-힣a-zA-Z0-9]{2,12}";
  public static final YearMonth EARLIEST_TENNIS_START = YearMonth.of(1900, 1);

  public OnboardingProfile {
    if (nickname == null || !nickname.matches(NICKNAME_PATTERN)
        || gender == null || ageGroup == null || tennisStartedOn == null
        || !Ntrp.isSupported(ntrp)) {
      throw new OnboardingProfileValidationException(Reason.INVALID_REQUIRED_VALUES);
    }
    MatchPreferences preferences = new MatchPreferences(
        sameGenderOnly, preferredMatchTypes, activityAreas, preferredTimeSlots);
    preferredMatchTypes = preferences.preferredMatchTypes();
    activityAreas = preferences.activityAreas();
    preferredTimeSlots = preferences.preferredTimeSlots();
  }

  public MatchPreferences matchPreferences() {
    return new MatchPreferences(
        sameGenderOnly, preferredMatchTypes, activityAreas, preferredTimeSlots);
  }

  public void requireTennisStartedBy(YearMonth currentMonth) {
    if (tennisStartedOn.isBefore(EARLIEST_TENNIS_START) || tennisStartedOn.isAfter(currentMonth)) {
      throw new OnboardingProfileValidationException(Reason.INVALID_TENNIS_START);
    }
  }
}
