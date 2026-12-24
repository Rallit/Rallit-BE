package com.rallit.domain.user.repository;

import com.rallit.domain.user.entity.RecentConditions;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecentConditionsRepository extends JpaRepository<RecentConditions, Long> {
}
