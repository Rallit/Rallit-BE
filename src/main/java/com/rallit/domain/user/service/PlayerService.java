package com.rallit.domain.user.service;

import com.rallit.domain.match.dto.response.MatchListItemResponse;
import com.rallit.domain.match.service.MatchDiscoveryService;
import com.rallit.domain.match.service.PlayedMatchService;
import com.rallit.domain.ranking.service.RankingService;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.domain.user.dto.PlayerResponse;
import com.rallit.domain.user.dto.PublicProfileResponse;
import com.rallit.domain.user.dto.RecentPlayerResponse;
import com.rallit.domain.user.entity.Ntrp;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import com.rallit.domain.user.enums.UserStatus;
import com.rallit.domain.user.exception.UserErrorStatus;
import com.rallit.domain.user.repository.FavoritePlayerRepository;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.config.TimeConfig;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PlayerService {
  private final UserRepository users;
  private final FavoritePlayerRepository favoritePlayers;
  private final AreaRepository areas;
  private final PlayedMatchService playedMatches;
  private final MatchDiscoveryService matches;
  private final RankingService rankings;
  private final Clock clock;

  public PageResponse<PlayerResponse> list(
      Long viewerId, BigDecimal minNtrp, BigDecimal maxNtrp, List<String> areaCodes,
      List<PreferredTimeSlot> timeSlots, int page, int size) {
    requireNtrpRange(minNtrp, maxNtrp);
    Set<String> codes = areaCodes == null ? Set.of() : Set.copyOf(areaCodes);
    if (!codes.isEmpty() && areas.findAllByCodeIn(codes).size() != codes.size()) {
      throw new GeneralException(UserErrorStatus.INVALID_ACTIVITY_AREA);
    }
    boolean anyTimeSlot = timeSlots == null || timeSlots.isEmpty();
    Page<User> players = users.findProposalCandidates(
        UserStatus.ACTIVE, viewerId,
        minNtrp == null && maxNtrp == null,
        minNtrp == null ? Ntrp.LOWEST : minNtrp,
        maxNtrp == null ? Ntrp.HIGHEST : maxNtrp,
        codes.isEmpty(), codes,
        anyTimeSlot,
        anyTimeSlot ? EnumSet.allOf(PreferredTimeSlot.class) : EnumSet.copyOf(timeSlots),
        PageRequest.of(page, size));
    Map<Long, User> withPreferences = findWithPreferences(players.map(User::getId).getContent());
    YearMonth currentMonth = currentMonth();
    return PageResponse.from(players.map(
        player -> PlayerResponse.from(withPreferences.get(player.getId()), currentMonth)));
  }

  public List<RecentPlayerResponse> recent(Long viewerId) {
    List<Long> companionIds = playedMatches.recentCompanionIds(viewerId);
    Map<Long, User> companions = findWithPreferences(companionIds);
    YearMonth currentMonth = currentMonth();
    return companionIds.stream().map(companions::get)
        .filter(User::isOnboardingCompleted)
        .map(companion -> RecentPlayerResponse.from(companion, currentMonth))
        .toList();
  }

  public PublicProfileResponse profile(Long viewerId, Long userId) {
    return PublicProfileResponse.from(
        findPlayer(userId), currentMonth(),
        playedMatches.latestMatchDate(userId).orElse(null),
        rankings.rankBadge(userId).orElse(null),
        playedMatches.headToHead(viewerId, userId).orElse(null),
        favoritePlayers.existsByUserIdAndPlayerId(viewerId, userId));
  }

  public PageResponse<MatchListItemResponse> hostedMatches(Long userId, int page, int size) {
    return matches.hostedBy(findPlayer(userId).getId(), page, size);
  }

  private User findPlayer(Long userId) {
    return users.findOnboardedById(userId)
        .orElseThrow(() -> new GeneralException(UserErrorStatus.USER_NOT_FOUND));
  }

  private Map<Long, User> findWithPreferences(List<Long> ids) {
    return ids.isEmpty() ? Map.of()
        : users.findAllWithAreasAndTimeSlotsByIdIn(ids).stream()
            .collect(Collectors.toMap(User::getId, Function.identity()));
  }

  private YearMonth currentMonth() {
    return YearMonth.from(clock.instant().atZone(TimeConfig.SERVICE_ZONE));
  }

  private void requireNtrpRange(BigDecimal minNtrp, BigDecimal maxNtrp) {
    boolean supported = (minNtrp == null || Ntrp.isSupported(minNtrp))
        && (maxNtrp == null || Ntrp.isSupported(maxNtrp));
    if (!supported || (minNtrp != null && maxNtrp != null && minNtrp.compareTo(maxNtrp) > 0)) {
      throw new GeneralException(UserErrorStatus.INVALID_PLAYER_NTRP);
    }
  }
}
