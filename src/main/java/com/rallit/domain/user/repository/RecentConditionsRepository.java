package com.rallit.domain.user.repository;

import com.rallit.domain.user.entity.RecentConditions;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecentConditionsRepository extends JpaRepository<RecentConditions, Long> {
  @Query("select c from RecentConditions c left join fetch c.matchTypes where c.userId = :userId")
  Optional<RecentConditions> findByUserId(@Param("userId") Long userId);
}
