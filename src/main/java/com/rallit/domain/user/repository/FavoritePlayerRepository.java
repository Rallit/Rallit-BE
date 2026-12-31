package com.rallit.domain.user.repository;

import com.rallit.domain.user.entity.FavoritePlayer;
import com.rallit.domain.user.entity.User;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface FavoritePlayerRepository extends Repository<FavoritePlayer, Long> {
  @Modifying
  @Query("""
      insert into FavoritePlayer (user, player, createdAt, updatedAt)
      values (:user, :player, :now, :now)
      on conflict (user, player) do nothing
      """)
  void saveIfAbsent(User user, User player, Instant now);

  @Modifying
  @Query("delete from FavoritePlayer f where f.user.id = :userId and f.player.id = :playerId")
  void delete(Long userId, Long playerId);

  boolean existsByUserIdAndPlayerId(Long userId, Long playerId);

  @Query("""
      select f.player.id from FavoritePlayer f
      where f.user.id = :userId and f.player.status = com.rallit.domain.user.enums.UserStatus.ACTIVE
      order by f.id desc
      """)
  List<Long> findActivePlayerIds(Long userId);
}
