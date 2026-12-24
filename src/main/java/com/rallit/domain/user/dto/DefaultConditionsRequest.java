package com.rallit.domain.user.dto;

import com.rallit.domain.match.enums.MatchType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Set;

public record DefaultConditionsRequest(
    Set<@NotNull MatchType> matchTypes,
    @Schema(description = "동성만 여부. 생략하거나 null이면 false로 저장합니다.",
        types = {"boolean", "null"}, example = "false")
        Boolean sameGenderOnly,
    @Schema(description = "희망 NTRP 최솟값. 1.0~4.0을 0.5 단위로 보냅니다. 없으면 null",
        types = {"number", "null"}, example = "2.5")
        BigDecimal minNtrp,
    @Schema(description = "희망 NTRP 최댓값. 4.0+는 숫자 4.0으로 보냅니다. 없으면 null",
        types = {"number", "null"}, example = "3.5")
        BigDecimal maxNtrp) {

  public DefaultConditionsRequest {
    matchTypes = matchTypes == null ? Set.of() : matchTypes;
    sameGenderOnly = sameGenderOnly != null && sameGenderOnly;
  }
}
