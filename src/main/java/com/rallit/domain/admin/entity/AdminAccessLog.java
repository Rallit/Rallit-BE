package com.rallit.domain.admin.entity;

import java.time.Instant;

import com.rallit.domain.admin.enums.AdminAccessAction;
import com.rallit.domain.match.entity.MatchApplication;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "admin_access_log")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminAccessLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private Long adminUserId;

	@Column(nullable = false, length = 45)
	private String ipAddress;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private AdminAccessAction action;

	@Column(nullable = false)
	private Long targetUserId;

	@Column(nullable = false)
	private Long matchApplicationId;

	@Column(nullable = false)
	private Instant accessedAt;

	public AdminAccessLog(Long adminUserId, String ipAddress, AdminAccessAction action, MatchApplication application,
			Instant accessedAt) {
		this.adminUserId = adminUserId;
		this.ipAddress = ipAddress;
		this.action = action;
		this.targetUserId = application.getApplicant().getId();
		this.matchApplicationId = application.getId();
		this.accessedAt = accessedAt;
	}
}
