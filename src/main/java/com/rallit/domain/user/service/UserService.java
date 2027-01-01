package com.rallit.domain.user.service;

import com.rallit.domain.match.enums.MatchApplicationStatus;
import com.rallit.domain.match.repository.MatchRepository;
import com.rallit.domain.region.entity.Area;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.domain.user.dto.AccountResponse;
import com.rallit.domain.user.dto.MatchPreferencesRequest;
import com.rallit.domain.user.dto.NicknameAvailabilityResponse;
import com.rallit.domain.user.dto.OnboardingRequest;
import com.rallit.domain.user.dto.ProfileUpdateRequest;
import com.rallit.domain.user.dto.ProposalSettingRequest;
import com.rallit.domain.user.dto.UserResponse;
import com.rallit.domain.user.entity.MatchPreferences;
import com.rallit.domain.user.entity.OnboardingProfile;
import com.rallit.domain.user.entity.SocialAccount;
import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.exception.OnboardingProfileValidationException;
import com.rallit.domain.user.exception.UserErrorStatus;
import com.rallit.domain.user.repository.SocialAccountRepository;
import com.rallit.domain.user.repository.UserConstraintViolations;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.code.BaseErrorCode;
import com.rallit.global.apiPayload.code.status.ErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.config.TimeConfig;
import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import java.util.function.Supplier;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {
  private final UserRepository users;
  private final AreaRepository areas;
  private final SocialAccountRepository accounts;
  private final MatchRepository matches;
  private final Clock clock;

  @Transactional(readOnly = true)
  public UserResponse getMe(Long userId) {
    return response(
        users.findById(userId).orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED)));
  }

  @Transactional(readOnly = true)
  public AccountResponse getAccount(Long userId) {
    User user = users.findById(userId).orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
    return AccountResponse.from(user, accounts.findFirstByUserIdOrderByIdAsc(userId).orElseThrow());
  }

  @Transactional(readOnly = true)
  public NicknameAvailabilityResponse checkNickname(Long userId, String nickname) {
    return new NicknameAvailabilityResponse(!users.isNicknameTakenByAnotherUser(nickname, userId));
  }

  @Transactional
  public UserResponse completeOnboarding(Long userId, OnboardingRequest request) {
    User user = users.findByIdForUpdate(userId).filter(current -> !current.isWithdrawn())
        .orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
    OnboardingProfile profile = resolveOnboardingProfile(request);
    if (user.isOnboardingCompleted()) {
      if (user.hasOnboardingProfile(profile)) return response(user);
      throw new GeneralException(UserErrorStatus.ONBOARDING_ALREADY_COMPLETED);
    }
    if (users.isNicknameTakenByAnotherUser(profile.nickname(), userId)) {
      throw new GeneralException(UserErrorStatus.NICKNAME_CONFLICT);
    }
    user.completeOnboarding(profile);
    flushNickname();
    return response(user);
  }

  @Transactional
  public UserResponse updateProfile(Long userId, ProfileUpdateRequest request) {
    User user = findActiveUserForUpdate(userId);
    Set<Area> selectedAreas = resolveActivityAreas(request.activityAreaCodes());
    MatchPreferences preferences = validated(() -> request.toPreferences(selectedAreas));
    if (user.getGender() != request.gender()
        && matches.existsOngoingByUserId(userId, MatchApplicationStatus.ACTIVE, clock.instant())) {
      throw new GeneralException(UserErrorStatus.GENDER_CHANGE_NOT_ALLOWED);
    }
    if (users.isNicknameTakenByAnotherUser(request.nickname(), userId)) {
      throw new GeneralException(UserErrorStatus.NICKNAME_CONFLICT);
    }
    user.updateProfile(request.nickname(), request.gender(), request.ageGroup(),
        request.ntrpOr(user.getNtrp()), preferences);
    if (request.proposalEnabled() != null) {
      user.changeProposalEnabled(request.proposalEnabled());
    }
    flushNickname();
    return response(user);
  }

  @Transactional
  public UserResponse updateMatchPreferences(Long userId, MatchPreferencesRequest request) {
    User user = findActiveUserForUpdate(userId);
    Set<Area> selectedAreas = resolveActivityAreas(request.activityAreaCodes());
    MatchPreferences preferences = validated(() -> request.toPreferences(selectedAreas));
    user.updateMatchPreferences(preferences);
    if (request.proposalEnabled() != null) {
      user.changeProposalEnabled(request.proposalEnabled());
    }
    return response(user);
  }

  @Transactional
  public UserResponse changeProposalSetting(Long userId, ProposalSettingRequest request) {
    User user = findActiveUserForUpdate(userId);
    user.changeProposalEnabled(request.proposalEnabled());
    return response(user);
  }

  private User findActiveUserForUpdate(Long userId) {
    User user = users.findByIdForUpdate(userId).filter(current -> !current.isWithdrawn())
        .orElseThrow(() -> new GeneralException(ErrorStatus._UNAUTHORIZED));
    if (!user.isOnboardingCompleted()) {
      throw new GeneralException(UserErrorStatus.ONBOARDING_REQUIRED);
    }
    return user;
  }

  private OnboardingProfile resolveOnboardingProfile(OnboardingRequest request) {
    Set<Area> selectedAreas = resolveActivityAreas(request.activityAreaCodes());
    return validated(() -> {
      OnboardingProfile profile = request.toProfile(selectedAreas);
      profile.requireTennisStartedBy(YearMonth.from(clock.instant().atZone(TimeConfig.SERVICE_ZONE)));
      return profile;
    });
  }

  private Set<Area> resolveActivityAreas(Set<String> areaCodes) {
    var selectedAreas = areaCodes.isEmpty() ? List.<Area>of() : areas.findAllByCodeIn(areaCodes);
    if (selectedAreas.size() != areaCodes.size()) {
      throw new GeneralException(UserErrorStatus.INVALID_ACTIVITY_AREA);
    }
    return Set.copyOf(selectedAreas);
  }

  private <T> T validated(Supplier<T> creation) {
    try {
      return creation.get();
    } catch (OnboardingProfileValidationException failure) {
      BaseErrorCode error = switch (failure.reason()) {
        case INVALID_REQUIRED_VALUES -> ErrorStatus._BAD_REQUEST;
        case INVALID_ACTIVITY_AREA -> UserErrorStatus.INVALID_ACTIVITY_AREA;
        case INVALID_MATCH_PREFERENCES -> UserErrorStatus.INVALID_MATCH_PREFERENCES;
        case INVALID_TENNIS_START -> UserErrorStatus.INVALID_TENNIS_START;
      };
      throw new GeneralException(error, failure);
    }
  }

  private void flushNickname() {
    try {
      users.flush();
    } catch (DataIntegrityViolationException failure) {
      if (!UserConstraintViolations.isNicknameConflict(failure)) throw failure;
      throw new GeneralException(UserErrorStatus.NICKNAME_CONFLICT);
    }
  }

  private UserResponse response(User user) {
    String displayName = accounts.findFirstByUserIdOrderByIdAsc(user.getId())
        .map(SocialAccount::getDisplayName).orElse(null);
    return UserResponse.from(user, displayName, YearMonth.from(clock.instant().atZone(TimeConfig.SERVICE_ZONE)));
  }
}
