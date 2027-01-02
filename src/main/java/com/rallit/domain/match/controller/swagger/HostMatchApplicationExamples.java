package com.rallit.domain.match.controller.swagger;

final class HostMatchApplicationExamples {
	private HostMatchApplicationExamples() {
	}

	static final String LIST = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "match": {
			      "matchId": 42,
			      "status": "RECRUITING",
			      "matchTypes": ["MIXED_DOUBLES"],
			      "startsAt": "2026-11-14T05:00:00Z",
			      "endsAt": "2026-11-14T07:00:00Z",
			      "recruitmentDeadline": "2026-11-14T03:00:00Z",
			      "participationFee": 3500,
			      "courtName": "장충테니스장",
			      "courtNumber": "3",
			      "cancellation": null
			    },
			    "recruitment": {
			      "capacity": 4,
			      "currentParticipantCount": 2,
			      "pendingCount": 1,
			      "male": {"recruitCount": 1, "occupiedCount": 0, "remainingCount": 1},
			      "female": {"recruitCount": 2, "occupiedCount": 1, "remainingCount": 1},
			      "recruitmentFilled": false,
			      "underCapacityFollowUpRequired": true
			    },
			    "pendingApplications": [{
			      "applicationId": 103,
			      "appliedAt": "2026-11-12T01:15:00Z",
			      "applicant": {
			        "userId": 11,
			        "nickname": "강민서",
			        "profileImageUrl": null,
			        "gender": "MALE",
			        "ntrp": 3.0,
			        "ageGroup": "TWENTIES",
			        "experienceYears": 2
			      }
			    }],
			    "participants": [{
			      "host": true,
			      "user": {
			        "userId": 7,
			        "nickname": "호스트",
			        "profileImageUrl": "/api/v1/users/7/profile-image",
			        "gender": "MALE",
			        "ntrp": 3.0,
			        "ageGroup": "THIRTIES",
			        "experienceYears": 2
			      }
			    }, {
			      "host": false,
			      "applicationId": 101,
			      "status": "CONFIRMED",
			      "acceptedAt": "2026-11-12T02:00:00Z",
			      "user": {
			        "userId": 9,
			        "nickname": "이윤경",
			        "profileImageUrl": null,
			        "gender": "FEMALE",
			        "ntrp": 3.0,
			        "ageGroup": "TWENTIES",
			        "experienceYears": 0
			      }
			    }]
			  }
			}
			""";

	static final String ACCEPT = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "applicationId": 103,
			    "status": "PAYMENT_PENDING",
			    "acceptedAt": "2026-11-12T03:00:00Z",
			    "paymentDueAt": "2026-11-13T03:00:00Z"
			  }
			}
			""";

	static final String REJECT = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {"applicationId": 103, "status": "REJECTED"}
			}
			""";

	static final String REJECTION_CANCELED = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {"applicationId": 103, "status": "PENDING"}
			}
			""";

	static final String UNAUTHORIZED =
			"{\"isSuccess\":false,\"code\":\"AUTH401\",\"message\":\"인증이 필요합니다.\"}";
	static final String NOT_MATCH_HOST =
			"{\"isSuccess\":false,\"code\":\"NOT_MATCH_HOST\",\"message\":\"매치를 개설한 호스트만 참가 신청을 관리할 수 있습니다.\"}";
	static final String MATCH_NOT_FOUND =
			"{\"isSuccess\":false,\"code\":\"MATCH_NOT_FOUND\",\"message\":\"매치를 찾을 수 없습니다.\"}";
	static final String APPLICATION_NOT_FOUND =
			"{\"isSuccess\":false,\"code\":\"APPLICATION_NOT_FOUND\",\"message\":\"참가 신청 내역을 찾을 수 없습니다.\"}";
	static final String APPLICATION_NOT_PENDING =
			"{\"isSuccess\":false,\"code\":\"APPLICATION_NOT_PENDING\",\"message\":\"수락 또는 거절을 기다리는 참가 신청이 아닙니다.\"}";
	static final String ACCEPT_DUE_PASSED =
			"{\"isSuccess\":false,\"code\":\"ACCEPT_DUE_PASSED\",\"message\":\"수락 기한이 지난 참가 신청입니다.\"}";
	static final String APPLICATION_NOT_REJECTED =
			"{\"isSuccess\":false,\"code\":\"APPLICATION_NOT_REJECTED\",\"message\":\"거절한 참가 신청만 되돌릴 수 있습니다.\"}";
	static final String SEAT_UNAVAILABLE =
			"{\"isSuccess\":false,\"code\":\"SEAT_UNAVAILABLE\",\"message\":\"해당 성별의 잔여석이 없습니다.\"}";
	static final String MATCH_NOT_RECRUITING =
			"{\"isSuccess\":false,\"code\":\"MATCH_NOT_RECRUITING\",\"message\":\"모집 중인 매치가 아닙니다.\"}";
	static final String HOST_MATCHES = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "items": [{
			      "matchId": 42,
			      "matchStatus": "RECRUITING",
			      "matchTypes": ["MIXED_DOUBLES"],
			      "startsAt": "2026-11-14T05:00:00Z",
			      "endsAt": "2026-11-14T07:00:00Z",
			      "courtName": "장충테니스장",
			      "areaCode": "11140",
			      "areaName": "중구",
			      "courtThumbnailUrl": "/api/v1/courts/1/thumbnail",
			      "participationFee": 3500,
			      "paymentAmount": 4500,
			      "minNtrp": 2.5,
			      "maxNtrp": 3.5,
			      "currentParticipantCount": 2,
			      "capacity": 4,
			      "sameGenderOnly": false,
			      "hostGender": null,
			      "ranked": false
			    }],
			    "page": 0,
			    "size": 20,
			    "hasNext": false,
			    "totalElements": 1
			  }
			}
			""";
	static final String HOST_MATCHES_FOR_PROPOSAL = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "items": [{
			      "matchId": 42,
			      "matchStatus": "RECRUITING",
			      "matchTypes": ["MIXED_DOUBLES"],
			      "startsAt": "2026-11-14T05:00:00Z",
			      "endsAt": "2026-11-14T07:00:00Z",
			      "courtName": "장충테니스장",
			      "areaCode": "11140",
			      "areaName": "중구",
			      "courtThumbnailUrl": "/api/v1/courts/1/thumbnail",
			      "participationFee": 3500,
			      "paymentAmount": 4500,
			      "minNtrp": 2.5,
			      "maxNtrp": 3.5,
			      "currentParticipantCount": 2,
			      "capacity": 4,
			      "sameGenderOnly": false,
			      "hostGender": null,
			      "ranked": false,
			      "proposalBlockReason": null
			    }, {
			      "matchId": 43,
			      "matchStatus": "RECRUITING",
			      "matchTypes": ["SINGLES"],
			      "startsAt": "2026-11-15T05:00:00Z",
			      "endsAt": "2026-11-15T07:00:00Z",
			      "courtName": "장충테니스장",
			      "areaCode": "11140",
			      "areaName": "중구",
			      "courtThumbnailUrl": "/api/v1/courts/1/thumbnail",
			      "participationFee": 5000,
			      "paymentAmount": 6000,
			      "minNtrp": 2.0,
			      "maxNtrp": 3.0,
			      "currentParticipantCount": 1,
			      "capacity": 2,
			      "sameGenderOnly": false,
			      "hostGender": null,
			      "ranked": false,
			      "proposalBlockReason": "PROPOSAL_DUPLICATED"
			    }],
			    "page": 0,
			    "size": 20,
			    "hasNext": false,
			    "totalElements": 2
			  }
			}
			""";
	static final String HOST_MATCHES_BY_STATUS = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "items": [{
			      "matchId": 41,
			      "matchStatus": "CONFIRMED",
			      "matchTypes": ["MIXED_DOUBLES"],
			      "startsAt": "2026-11-14T05:00:00Z",
			      "endsAt": "2026-11-14T07:00:00Z",
			      "courtName": "장충테니스장",
			      "areaCode": "11140",
			      "areaName": "중구",
			      "courtThumbnailUrl": "/api/v1/courts/1/thumbnail",
			      "participationFee": 3500,
			      "paymentAmount": 4500,
			      "minNtrp": 2.5,
			      "maxNtrp": 3.5,
			      "currentParticipantCount": 3,
			      "capacity": 4,
			      "sameGenderOnly": false,
			      "hostGender": null,
			      "ranked": false
			    }, {
			      "matchId": 42,
			      "matchStatus": "RECRUITING",
			      "matchTypes": ["SINGLES"],
			      "startsAt": "2026-11-15T05:00:00Z",
			      "endsAt": "2026-11-15T07:00:00Z",
			      "courtName": "장충테니스장",
			      "areaCode": "11140",
			      "areaName": "중구",
			      "courtThumbnailUrl": "/api/v1/courts/1/thumbnail",
			      "participationFee": 5000,
			      "paymentAmount": 6000,
			      "minNtrp": 2.0,
			      "maxNtrp": 3.0,
			      "currentParticipantCount": 1,
			      "capacity": 2,
			      "sameGenderOnly": false,
			      "hostGender": null,
			      "ranked": false
			    }],
			    "page": 0,
			    "size": 20,
			    "hasNext": false,
			    "totalElements": 2
			  }
			}
			""";
	static final String CANCEL = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "matchId": 42,
			    "status": "CANCELED",
			    "cancellation": {
			      "reason": "NOT_ENOUGH_PLAYERS",
			      "detail": null,
			      "canceledAt": "2026-11-13T09:00:00Z"
			    }
			  }
			}
			""";
	static final String MATCH_NOT_HOST =
			"{\"isSuccess\":false,\"code\":\"MATCH_NOT_HOST\",\"message\":\"매치를 개설한 호스트만 매치를 취소할 수 있습니다.\"}";
	static final String MATCH_CANCEL_DETAIL_REQUIRED =
			"{\"isSuccess\":false,\"code\":\"MATCH_CANCEL_DETAIL_REQUIRED\",\"message\":\"기타를 선택하면 취소 사유를 직접 입력해 주세요.\"}";
	static final String MATCH_CANCEL_CLOSED =
			"{\"isSuccess\":false,\"code\":\"MATCH_CANCEL_CLOSED\",\"message\":\"경기가 시작된 뒤에는 매치를 취소할 수 없습니다.\"}";
	static final String MATCH_RECRUITMENT_CLOSED =
			"{\"isSuccess\":false,\"code\":\"MATCH_RECRUITMENT_CLOSED\",\"message\":\"모집 기한이 지난 매치입니다.\"}";
	static final String MATCH_NOT_CANCELABLE =
			"{\"isSuccess\":false,\"code\":\"MATCH_NOT_CANCELABLE\",\"message\":\"이미 취소됐거나 끝난 매치는 취소할 수 없습니다.\"}";
	static final String EXTEND_RECRUITMENT = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "matchId": 42,
			    "status": "RECRUITING",
			    "recruitmentDeadline": "2026-11-14T03:00:00Z",
			    "recruitmentExtendedAt": "2026-11-13T07:30:00Z"
			  }
			}
			""";
	static final String CONFIRM = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "matchId": 42,
			    "status": "CONFIRMED",
			    "confirmedAt": "2026-11-13T07:30:00Z"
			  }
			}
			""";
	static final String MATCH_FOLLOW_UP_NOT_HOST =
			"{\"isSuccess\":false,\"code\":\"MATCH_NOT_HOST\",\"message\":\"매치를 개설한 호스트만 인원 미달 후속 조치를 선택할 수 있습니다.\"}";
	static final String MATCH_NOT_UNDER_CAPACITY =
			"{\"isSuccess\":false,\"code\":\"MATCH_NOT_UNDER_CAPACITY\",\"message\":\"인원 미달 후속 조치를 선택할 수 있는 매치가 아닙니다.\"}";
	static final String MATCH_NO_PARTICIPANTS =
			"{\"isSuccess\":false,\"code\":\"MATCH_NO_PARTICIPANTS\",\"message\":\"자리를 잡은 참가자가 없어 지금 인원으로 진행할 수 없습니다.\"}";
}
