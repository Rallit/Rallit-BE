package com.rallit.domain.user.dto;

import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.user.entity.DefaultConditions;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

public record DefaultConditionsResponse(
    List<MatchType> matchTypes,
    boolean sameGenderOnly,
    @Schema(description = "희망 NTRP 최솟값. 저장한 값이 없으면 null",
        types = {"number", "null"}, example = "2.5") BigDecimal minNtrp,
    @Schema(description = "희망 NTRP 최댓값. 4.0+는 4.0이며 저장한 값이 없으면 null",
        types = {"number", "null"}, example = "3.5") BigDecimal maxNtrp) {

  public static DefaultConditionsResponse from(DefaultConditions conditions) {
    return new DefaultConditionsResponse(conditions.getMatchTypes().stream().sorted().toList(),
        conditions.isSameGenderOnly(), conditions.getMinNtrp(), conditions.getMaxNtrp());
  }
}
