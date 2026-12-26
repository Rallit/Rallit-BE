package com.rallit.domain.notification.controller.swagger;

final class NotificationExamples {
	private NotificationExamples() {
	}

	static final String LIST = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "items": [
			      {
			        "notificationId": 305,
			        "type": "APPLICATION_RECEIVED",
			        "category": "HOSTING",
			        "title": "테니스초보님이 매치를 신청했어요",
			        "body": "12.23(수) 14시 · 장충 테니스장",
			        "createdAt": "2026-12-20T03:00:00Z",
			        "read": false,
			        "profileImageUrl": "/api/v1/users/12/profile-image",
			        "matchId": 42,
			        "applicationId": 88,
			        "proposalId": null
			      },
			      {
			        "notificationId": 301,
			        "type": "PROPOSAL_RECEIVED",
			        "category": "PARTICIPATING",
			        "title": "새로운 제안이 도착했어요",
			        "body": "12.24(목) 10시 · 목동 테니스장",
			        "createdAt": "2026-12-19T09:30:00Z",
			        "read": true,
			        "profileImageUrl": null,
			        "matchId": 40,
			        "applicationId": null,
			        "proposalId": 71
			      }
			    ],
			    "page": 0,
			    "size": 20,
			    "hasNext": false,
			    "totalElements": 2
			  }
			}
			""";
	static final String EMPTY = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {"items": [], "page": 0, "size": 20, "hasNext": false, "totalElements": 0}
			}
			""";
	static final String READ = "{\"isSuccess\":true,\"code\":\"COMMON200\",\"message\":\"성공입니다.\"}";
	static final String BAD_REQUEST = "{\"isSuccess\":false,\"code\":\"COMMON400\",\"message\":\"잘못된 요청입니다.\"}";
	static final String UNAUTHORIZED = "{\"isSuccess\":false,\"code\":\"AUTH401\",\"message\":\"인증이 필요합니다.\"}";
	static final String NOT_FOUND =
			"{\"isSuccess\":false,\"code\":\"NOTIFICATION_NOT_FOUND\",\"message\":\"알림을 찾을 수 없습니다.\"}";
	static final String PUBLIC_KEY = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "publicKey": "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8"
			  }
			}
			""";
	static final String SUBSCRIBED =
			"{\"isSuccess\":true,\"code\":\"COMMON200\",\"message\":\"성공입니다.\",\"result\":{\"subscriptionId\":7}}";
	static final String WEB_PUSH_UNAVAILABLE =
			"{\"isSuccess\":false,\"code\":\"WEB_PUSH_UNAVAILABLE\",\"message\":\"웹 푸시를 사용할 수 없습니다.\"}";
}
