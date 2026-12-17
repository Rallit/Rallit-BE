package com.rallit.domain.user.dto;

import com.rallit.domain.region.entity.Area;
import com.rallit.domain.user.entity.MatchPreferences;
import com.rallit.domain.user.enums.PreferredMatchType;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record MatchPreferencesRequest(
    Boolean sameGenderOnly,
    Set<@NotNull PreferredMatchType> preferredMatchTypes,
    @Size(max = MatchPreferences.MAX_ACTIVITY_AREAS)
        Set<@NotNull @Pattern(regexp = "[0-9]{5}") String> activityAreaCodes,
    Set<@NotNull PreferredTimeSlot> preferredTimeSlots) {

  public MatchPreferencesRequest {
    sameGenderOnly = sameGenderOnly != null && sameGenderOnly;
    preferredMatchTypes = preferredMatchTypes == null ? Set.of() : preferredMatchTypes;
    activityAreaCodes = activityAreaCodes == null ? Set.of() : activityAreaCodes;
    preferredTimeSlots = preferredTimeSlots == null ? Set.of() : preferredTimeSlots;
  }

  public MatchPreferences toPreferences(Set<Area> areas) {
    return new MatchPreferences(sameGenderOnly, preferredMatchTypes, areas, preferredTimeSlots);
  }
}
