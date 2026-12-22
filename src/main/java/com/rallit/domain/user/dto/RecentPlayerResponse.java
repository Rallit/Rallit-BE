package com.rallit.domain.user.dto;

import com.rallit.domain.region.dto.RegionResponse;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.YearMonth;
import java.util.List;

public record RecentPlayerResponse(
    Long userId,
    String nickname,
    @Schema(description = ProfileImageResponse.URL_DESCRIPTION + " 등록된 사진이 없으면 null입니다.",
        example = "/api/v1/users/1/profile-image", types = {"string", "null"})
    String profileImageUrl,
    @Schema(description = "현재 연월 기준 만 구력(년). 1년 미만은 0, 시작 연월이 없으면 null",
        types = {"integer", "null"}, example = "3") Integer experienceYears,
    @Schema(allowableValues = {"1.0", "1.5", "2.0", "2.5", "3.0", "3.5", "4.0+"}) String ntrp,
    @Schema(description = "활동 지역(자치구). 코드 오름차순, 최대 3개")
    List<RegionResponse> activityAreas,
    List<PreferredTimeSlot> preferredTimeSlots,
    @Schema(description = PublicProfileResponse.PROPOSAL_AVAILABLE_DESCRIPTION)
    boolean proposalAvailable) {

  public static RecentPlayerResponse from(User user, YearMonth currentMonth) {
    PlayerResponse player = PlayerResponse.from(user, currentMonth);
    return new RecentPlayerResponse(
        player.userId(), player.nickname(), player.profileImageUrl(), player.experienceYears(),
        player.ntrp(), player.activityAreas(), player.preferredTimeSlots(),
        user.canReceiveProposals());
  }
}
