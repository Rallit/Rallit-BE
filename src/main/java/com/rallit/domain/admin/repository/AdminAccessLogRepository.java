package com.rallit.domain.admin.repository;

import com.rallit.domain.admin.entity.AdminAccessLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminAccessLogRepository extends JpaRepository<AdminAccessLog, Long> {
}
