package com.rallit.domain.user.dto;

import com.rallit.domain.match.dto.request.MatchTime;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalTime;
import java.time.temporal.ChronoField;

public record SavedTimeRequest(
    @Schema(description = "시작 시각(HH:mm). 정시만 보낼 수 있습니다.", example = "16:00")
        @NotNull @Pattern(regexp = START_PATTERN) String startTime,
    @Schema(description = "종료 시각(HH:mm). 정시만 보낼 수 있으며 24:00까지 받습니다.", example = "19:00")
        @NotNull @Pattern(regexp = END_PATTERN) String endTime) {
  private static final String START_PATTERN = "(?:[01][0-9]|2[0-3]):00";
  private static final String END_PATTERN = START_PATTERN + "|24:00";

  public int startMinute() {
    return LocalTime.parse(startTime).get(ChronoField.MINUTE_OF_DAY);
  }

  public int endMinute() {
    return MatchTime.endMinuteOfDay(endTime);
  }
}
