package com.rallit.domain.user.dto;

import com.rallit.domain.match.dto.response.HeadToHeadResponse;
import com.rallit.domain.ranking.dto.RankBadgeResponse;
import com.rallit.domain.region.dto.RegionResponse;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.AgeGroup;
import com.rallit.domain.user.enums.Gender;
import com.rallit.domain.user.enums.PreferredMatchType;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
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
    @Schema(description = "가장 최근에 진행한 매치의 시작일(서울 기준). 진행한 매치가 없으면 null",
        types = {"string", "null"}, format = "date", example = "2026-12-14")
    LocalDate recentMatchDate,
    @Schema(description = "닉네임 옆에 보여 주는 지난달 월간 랭킹의 순위. 지난달 순위가 없으면 null",
        types = {"object", "null"})
    RankBadgeResponse rankBadge,
    @Schema(description = "나와 이 회원이 상대 팀으로 겨룬 매치의 전적. 겨룬 매치가 없거나 내 프로필이면 null",
        types = {"object", "null"})
    HeadToHeadResponse headToHead,
    @Schema(description = PublicProfileResponse.PROPOSAL_AVAILABLE_DESCRIPTION)
    boolean proposalAvailable,
    @Schema(description = "내가 이 회원을 관심 플레이어로 등록했는지 여부. 내 프로필은 항상 false")
    boolean favorite) {
  static final String PROPOSAL_AVAILABLE_DESCRIPTION = "이 회원에게 지금 경기 제안을 보낼 수 있는지 여부. "
      + "제안 받기를 켰고 선호 시간대와 선호 경기 방식을 모두 입력했을 때만 true";

  public static PublicProfileResponse from(
      User user, YearMonth currentMonth, LocalDate recentMatchDate,
      RankBadgeResponse rankBadge, HeadToHeadResponse headToHead, boolean favorite) {
    return new PublicProfileResponse(
        user.getId(), user.getNickname(),
        user.getProfileImageKey() == null ? null : ProfileImageResponse.urlFor(user.getId()),
        user.getGender(), user.getAgeGroup(),
        user.experienceYears(currentMonth),
        UserProfileResponse.formatNtrp(user.getNtrp()),
        user.getPreferredMatchTypes().stream().sorted().toList(),
        PlayerResponse.activityAreas(user),
        user.getPreferredTimeSlots().stream().sorted().toList(),
        recentMatchDate,
        rankBadge,
        headToHead,
        user.canReceiveProposals(),
        favorite);
  }
}
