package com.rallit.domain.user.entity;

import com.rallit.domain.region.entity.Area;
import com.rallit.domain.user.enums.PreferredMatchType;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import com.rallit.domain.user.exception.OnboardingProfileValidationException;
import com.rallit.domain.user.exception.OnboardingProfileValidationException.Reason;
import java.util.Objects;
import java.util.Set;

public record MatchPreferences(
    boolean sameGenderOnly,
    Set<PreferredMatchType> preferredMatchTypes,
    Set<Area> activityAreas,
    Set<PreferredTimeSlot> preferredTimeSlots) {

  public static final int MAX_ACTIVITY_AREAS = 3;

  public MatchPreferences {
    preferredMatchTypes = preferredMatchTypes == null ? Set.of() : preferredMatchTypes;
    activityAreas = activityAreas == null ? Set.of() : activityAreas;
    preferredTimeSlots = preferredTimeSlots == null ? Set.of() : preferredTimeSlots;
    if (containsNull(preferredMatchTypes) || containsNull(preferredTimeSlots)) {
      throw new OnboardingProfileValidationException(Reason.INVALID_REQUIRED_VALUES);
    }
    if (containsNull(activityAreas) || activityAreas.size() > MAX_ACTIVITY_AREAS) {
      throw new OnboardingProfileValidationException(Reason.INVALID_ACTIVITY_AREA);
    }
    if (sameGenderOnly && preferredMatchTypes.contains(PreferredMatchType.MIXED_DOUBLES)) {
      throw new OnboardingProfileValidationException(Reason.INVALID_MATCH_PREFERENCES);
    }
    preferredMatchTypes = Set.copyOf(preferredMatchTypes);
    activityAreas = Set.copyOf(activityAreas);
    preferredTimeSlots = Set.copyOf(preferredTimeSlots);
  }

  private static boolean containsNull(Set<?> values) {
    return values.stream().anyMatch(Objects::isNull);
  }
}
