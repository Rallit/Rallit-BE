package com.rallit.domain.user.repository;

import com.rallit.domain.user.entity.SavedTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SavedTimeRepository extends JpaRepository<SavedTime, Long> {
  List<SavedTime> findAllByUserIdOrderById(Long userId);

  Optional<SavedTime> findByIdAndUserId(Long id, Long userId);
}
