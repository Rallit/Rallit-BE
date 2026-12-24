package com.rallit.domain.user.dto;

import com.rallit.domain.user.entity.SavedTime;
import io.swagger.v3.oas.annotations.media.Schema;

public record SavedTimeResponse(
    @Schema(description = "삭제할 때 쓰는 ID", example = "7") Long id,
    @Schema(description = "시작 시각(HH:mm)", example = "16:00") String startTime,
    @Schema(description = "종료 시각(HH:mm). 자정은 24:00입니다.", example = "19:00") String endTime) {

  public static SavedTimeResponse from(SavedTime time) {
    return new SavedTimeResponse(time.getId(), format(time.getStartMinute()), format(time.getEndMinute()));
  }

  private static String format(int minuteOfDay) {
    return "%02d:%02d".formatted(minuteOfDay / 60, minuteOfDay % 60);
  }
}
