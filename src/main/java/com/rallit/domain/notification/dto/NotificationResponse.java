package com.rallit.domain.notification.dto;

import java.time.Instant;

import com.rallit.domain.notification.entity.Notification;
import com.rallit.domain.notification.enums.NotificationCategory;
import com.rallit.domain.notification.enums.NotificationType;
import com.rallit.domain.user.dto.ProfileImageResponse;
import com.rallit.domain.user.entity.User;
import io.swagger.v3.oas.annotations.media.Schema;

public record NotificationResponse(Long notificationId,
		@Schema(description = "알림 종류. 눌렀을 때 이동할 화면은 이 값으로 정하고, `MATCH_REMINDER`는 `category`도 함께 봅니다.")
		NotificationType type,
		@Schema(description = "받는 사람이 연 매치의 알림이면 `HOSTING`, 아니면 `PARTICIPATING`") NotificationCategory category,
		@Schema(description = "첫 줄에 그대로 보여 줄 문구", example = "테니스초보님이 매치를 신청했어요") String title,
		@Schema(description = "둘째 줄에 그대로 보여 줄 문구", example = "12.23(수) 14시 · 장충 테니스장") String body,
		@Schema(description = "알림이 생긴 시각. 오늘, 최근 7일, 이전 구간과 '10분' 같은 표기는 이 값으로 계산합니다.") Instant createdAt,
		@Schema(description = "읽었으면 true") boolean read,
		@Schema(description = "상대 회원의 프로필 사진. " + ProfileImageResponse.URL_DESCRIPTION
				+ " 상대가 등록한 사진이 없거나, 매치 확정 알림이거나, 호스트가 받는 경기 예정, 인원 미달, 경기 1시간 전 자동 종료, 경기 결과 입력 알림이면 null입니다.", types = {"string", "null"}) String profileImageUrl,
		Long matchId,
		@Schema(description = "신청 ID. 제안 알림, 인원 미달 알림, 경기 결과 입력 알림, 호스트가 받는 경기 예정과 경기 1시간 전 자동 진행·종료 알림이면 null",
				types = {"integer", "null"}) Long applicationId,
		@Schema(description = "제안 알림이면 제안 ID, 나머지는 null", types = {"integer", "null"}) Long proposalId) {

	public static NotificationResponse from(Notification notification) {
		var application = notification.getApplication();
		var proposal = notification.getProposal();
		return new NotificationResponse(notification.getId(), notification.getType(), notification.getCategory(),
				notification.getTitle(), notification.getBody(), notification.getCreatedAt(),
				notification.getReadAt() != null, profileImageUrl(notification), notification.getMatch().getId(),
				application == null ? null : application.getId(), proposal == null ? null : proposal.getId());
	}

	private static String profileImageUrl(Notification notification) {
		if (notification.getType() == NotificationType.MATCH_CONFIRMED) {
			return null;
		}
		User counterpart = notification.getCounterpart();
		return counterpart == null || counterpart.getProfileImageKey() == null
				? null : ProfileImageResponse.urlFor(counterpart.getId());
	}
}
