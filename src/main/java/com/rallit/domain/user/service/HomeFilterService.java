package com.rallit.domain.user.service;

import com.rallit.domain.match.enums.MatchType;
import com.rallit.domain.region.dto.RegionResponse;
import com.rallit.domain.region.entity.Area;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.domain.user.dto.DefaultConditionsRequest;
import com.rallit.domain.user.dto.DefaultConditionsResponse;
import com.rallit.domain.user.dto.SavedTimeRequest;
import com.rallit.domain.user.dto.SavedTimeResponse;
import com.rallit.domain.user.entity.DefaultConditions;
import com.rallit.domain.user.entity.Ntrp;
import com.rallit.domain.user.entity.SavedTime;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.exception.UserErrorStatus;
import com.rallit.domain.user.repository.DefaultConditionsRepository;
import com.rallit.domain.user.repository.SavedTimeRepository;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.code.status.ErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class HomeFilterService {
  private final UserRepository users;
  private final AreaRepository areas;
  private final SavedTimeRepository savedTimes;
  private final DefaultConditionsRepository defaultConditions;

  @Transactional(readOnly = true)
  public List<RegionResponse> getFavoriteAreas(Long userId) {
    return requireActive(users.findById(userId)).getFavoriteAreas().stream()
        .sorted(Comparator.comparing(Area::getCode))
        .map(this::toResponse)
        .toList();
  }

  @Transactional
  public RegionResponse addFavoriteArea(Long userId, String areaCode) {
    User user = requireActive(users.findByIdForUpdate(userId));
    Area area = areas.findByCode(areaCode)
        .orElseThrow(() -> new GeneralException(UserErrorStatus.INVALID_FAVORITE_AREA));
    user.addFavoriteArea(area);
    return toResponse(area);
  }

  @Transactional
  public void removeFavoriteArea(Long userId, String areaCode) {
    requireActive(users.findByIdForUpdate(userId)).removeFavoriteArea(areaCode);
  }

  @Transactional(readOnly = true)
  public List<SavedTimeResponse> getSavedTimes(Long userId) {
    requireActive(users.findById(userId));
    return savedTimes.findAllByUserIdOrderById(userId).stream().map(SavedTimeResponse::from).toList();
  }

  @Transactional
  public SavedTimeResponse addSavedTime(Long userId, SavedTimeRequest request) {
    User user = requireActive(users.findByIdForUpdate(userId));
    int startMinute = request.startMinute();
    int endMinute = request.endMinute();
    if (startMinute >= endMinute) {
      throw new GeneralException(UserErrorStatus.INVALID_SAVED_TIME);
    }
    List<SavedTime> saved = savedTimes.findAllByUserIdOrderById(userId);
    if (saved.stream().anyMatch(time -> time.isSameRange(startMinute, endMinute))) {
      throw new GeneralException(UserErrorStatus.SAVED_TIME_DUPLICATED);
    }
    if (saved.size() >= SavedTime.MAX_PER_USER) {
      throw new GeneralException(UserErrorStatus.SAVED_TIME_LIMIT_REACHED);
    }
    return SavedTimeResponse.from(savedTimes.save(new SavedTime(user, startMinute, endMinute)));
  }

  @Transactional
  public void deleteSavedTime(Long userId, Long savedTimeId) {
    requireActive(users.findByIdForUpdate(userId));
    savedTimes.delete(savedTimes.findByIdAndUserId(savedTimeId, userId)
        .orElseThrow(() -> new GeneralException(UserErrorStatus.SAVED_TIME_NOT_FOUND)));
  }

  @Transactional(readOnly = true)
  public DefaultConditionsResponse getDefaultConditions(Long userId) {
    requireActive(users.findById(userId));
    return DefaultConditionsResponse.from(findOrCreateDefaultConditions(userId));
  }

  @Transactional
  public DefaultConditionsResponse saveDefaultConditions(Long userId, DefaultConditionsRequest request) {
    requireActive(users.findByIdForUpdate(userId));
    if (request.sameGenderOnly() && request.matchTypes().contains(MatchType.MIXED_DOUBLES)) {
      throw new GeneralException(UserErrorStatus.INVALID_MATCH_PREFERENCES);
    }
    requireNtrpRange(request.minNtrp(), request.maxNtrp());
    DefaultConditions conditions = findOrCreateDefaultConditions(userId);
    conditions.replace(
        request.matchTypes(), request.sameGenderOnly(), request.minNtrp(), request.maxNtrp());
    return DefaultConditionsResponse.from(defaultConditions.save(conditions));
  }

  private DefaultConditions findOrCreateDefaultConditions(Long userId) {
    return defaultConditions.findById(userId).orElseGet(() -> new DefaultConditions(userId));
  }

  private void requireNtrpRange(BigDecimal minNtrp, BigDecimal maxNtrp) {
    boolean supported = (minNtrp == null || Ntrp.isSupported(minNtrp))
        && (maxNtrp == null || Ntrp.isSupported(maxNtrp));
    if (!supported || (minNtrp != null && maxNtrp != null && minNtrp.compareTo(maxNtrp) > 0)) {
      throw new GeneralException(UserErrorStatus.INVALID_PLAYER_NTRP);
    }
  }

  private RegionResponse toResponse(Area area) {
    return new RegionResponse(area.getCode(), area.getName());
  }

  private User requireActive(Optional<User> found) {
    User user = found.filter(current -> !current.isWithdrawn())
        .orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
    if (!user.isOnboardingCompleted()) {
      throw new GeneralException(UserErrorStatus.ONBOARDING_REQUIRED);
    }
    return user;
  }
}
