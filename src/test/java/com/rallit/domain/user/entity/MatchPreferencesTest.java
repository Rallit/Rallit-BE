package com.rallit.domain.user.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.rallit.domain.region.entity.Area;
import com.rallit.domain.user.enums.PreferredMatchType;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import com.rallit.domain.user.exception.OnboardingProfileValidationException;
import com.rallit.domain.user.exception.OnboardingProfileValidationException.Reason;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class MatchPreferencesTest {
  @Test
  void treatsMissingSelectionsAsEmpty() {
    MatchPreferences preferences = new MatchPreferences(true, null, null, null);

    assertThat(preferences.sameGenderOnly()).isTrue();
    assertThat(preferences.preferredMatchTypes()).isEmpty();
    assertThat(preferences.activityAreas()).isEmpty();
    assertThat(preferences.preferredTimeSlots()).isEmpty();
  }

  @Test
  void rejectsSelectionsThatBreakOnboardingRules() {
    Set<Area> areas = Set.of(mock(Area.class));
    Set<PreferredTimeSlot> slots = Set.of(PreferredTimeSlot.WEEKEND_MORNING);
    Set<Area> tooManyAreas = Set.of(mock(Area.class), mock(Area.class), mock(Area.class),
        mock(Area.class));

    assertReason(() -> new MatchPreferences(false, Set.of(PreferredMatchType.SINGLES),
        tooManyAreas, slots), Reason.INVALID_ACTIVITY_AREA);
    assertReason(() -> new MatchPreferences(true, Set.of(PreferredMatchType.MIXED_DOUBLES),
        areas, slots), Reason.INVALID_MATCH_PREFERENCES);
    assertReason(() -> new MatchPreferences(false, new HashSet<>(Collections.singleton(null)),
        areas, slots), Reason.INVALID_REQUIRED_VALUES);
    assertReason(() -> new MatchPreferences(false, Set.of(PreferredMatchType.SINGLES),
        areas, new HashSet<>(Collections.singleton(null))), Reason.INVALID_REQUIRED_VALUES);
    assertReason(() -> new MatchPreferences(false, Set.of(PreferredMatchType.SINGLES),
        new HashSet<>(Collections.singleton(null)), slots), Reason.INVALID_ACTIVITY_AREA);
  }

  private void assertReason(ThrowingCallable creation, Reason expected) {
    assertThatThrownBy(creation)
        .isInstanceOfSatisfying(OnboardingProfileValidationException.class,
            failure -> assertThat(failure.reason()).isEqualTo(expected));
  }
}
