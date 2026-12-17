package com.rallit.domain.user.dto;

import com.rallit.domain.region.entity.Area;
import com.rallit.domain.user.entity.MatchPreferences;
import com.rallit.domain.user.enums.PreferredMatchType;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record MatchPreferencesRequest(
    Boolean sameGenderOnly,
    Set<@NotNull PreferredMatchType> preferredMatchTypes,
    @Size(max = MatchPreferences.MAX_ACTIVITY_AREAS)
        Set<@NotNull @Pattern(regexp = "[0-9]{5}") String> activityAreaCodes,
    Set<@NotNull PreferredTimeSlot> preferredTimeSlots,
    @Schema(description = "다른 회원의 경기 제안을 받을지 여부. 생략하거나 null이면 저장된 값을 유지합니다.",
        types = {"boolean", "null"})
        Boolean proposalEnabled) {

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
