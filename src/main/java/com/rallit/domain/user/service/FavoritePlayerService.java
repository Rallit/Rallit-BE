package com.rallit.domain.user.service;

import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.exception.UserErrorStatus;
import com.rallit.domain.user.repository.FavoritePlayerRepository;
import com.rallit.domain.user.repository.UserRepository;
import com.rallit.global.apiPayload.exception.GeneralException;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class FavoritePlayerService {
  private final FavoritePlayerRepository favoritePlayers;
  private final UserRepository users;
  private final Clock clock;

  public void add(Long userId, Long playerId) {
    if (userId.equals(playerId)) {
      throw new GeneralException(UserErrorStatus.SELF_FAVORITE_PLAYER);
    }
    User player = users.findById(playerId).filter(User::isOnboardingCompleted)
        .orElseThrow(() -> new GeneralException(UserErrorStatus.USER_NOT_FOUND));
    favoritePlayers.saveIfAbsent(users.getReferenceById(userId), player, clock.instant());
  }

  public void remove(Long userId, Long playerId) {
    favoritePlayers.delete(userId, playerId);
  }
}
