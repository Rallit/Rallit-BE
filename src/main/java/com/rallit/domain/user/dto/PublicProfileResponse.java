package com.rallit.domain.user.dto;

import com.rallit.domain.region.dto.RegionResponse;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.AgeGroup;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.enums.PreferredMatchType;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.YearMonth;
import java.util.List;

public record PublicProfileResponse(
    Long userId,
    String nickname,
    @Schema(description = ProfileImageResponse.URL_DESCRIPTION + " 등록된 사진이 없으면 null입니다.",
        example = "/api/v1/users/1/profile-image", types = {"string", "null"})
    String profileImageUrl,
    Gender gender,
    AgeGroup ageGroup,
    @Schema(description = "현재 연월 기준 만 구력(년). 1년 미만은 0, 시작 연월이 없으면 null",
        types = {"integer", "null"}, example = "3") Integer experienceYears,
    @Schema(allowableValues = {"1.0", "1.5", "2.0", "2.5", "3.0", "3.5", "4.0+"}) String ntrp,
    List<PreferredMatchType> preferredMatchTypes,
    @Schema(description = "활동 지역(자치구). 코드 오름차순, 최대 3개")
    List<RegionResponse> activityAreas,
    List<PreferredTimeSlot> preferredTimeSlots,
    @Schema(description = "이 회원이 경기 제안을 받는지 여부")
    boolean proposalEnabled) {

  public static PublicProfileResponse from(User user, YearMonth currentMonth) {
    return new PublicProfileResponse(
        user.getId(), user.getNickname(),
        user.getProfileImageKey() == null ? null : ProfileImageResponse.urlFor(user.getId()),
        user.getGender(), user.getAgeGroup(),
        user.experienceYears(currentMonth),
        UserProfileResponse.formatNtrp(user.getNtrp()),
        user.getPreferredMatchTypes().stream().sorted().toList(),
        PlayerResponse.activityAreas(user),
        user.getPreferredTimeSlots().stream().sorted().toList(),
        user.isProposalEnabled());
  }
}
