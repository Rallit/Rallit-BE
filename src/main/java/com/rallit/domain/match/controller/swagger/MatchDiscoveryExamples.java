package com.rallit.domain.match.controller.swagger;

final class MatchDiscoveryExamples {
	private MatchDiscoveryExamples() {
	}

	static final String LIST = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "items": [{
			      "matchId": 42,
			      "matchStatus": "RECRUITING",
			      "matchTypes": ["SINGLES"],
			      "startsAt": "2026-11-15T05:00:00Z",
			      "endsAt": "2026-11-15T07:00:00Z",
			      "courtName": "랠릿 데모 마포 코트",
			      "areaCode": "11440",
			      "areaName": "마포구",
			      "courtThumbnailUrl": "/api/v1/courts/1/thumbnail",
			      "participationFee": 8000,
			      "paymentAmount": 9000,
			      "minNtrp": 2.5,
			      "maxNtrp": 3.5,
			      "currentParticipantCount": 1,
			      "capacity": 2,
			      "sameGenderOnly": true,
			      "hostGender": "FEMALE",
			      "ranked": false
			    }],
			    "page": 0,
			    "size": 20,
			    "hasNext": false,
			    "totalElements": 1
			  }
			}
			""";

	static final String FINISHED_LIST = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "items": [{
			      "resultConfirmAt": "2026-11-18T07:00:00Z",
			      "match": {
			        "matchId": 42,
			        "matchStatus": "CONFIRMED",
			        "matchTypes": ["SINGLES"],
			        "startsAt": "2026-11-15T05:00:00Z",
			        "endsAt": "2026-11-15T07:00:00Z",
			        "courtName": "랠릿 데모 마포 코트",
			        "areaCode": "11440",
			        "areaName": "마포구",
			        "courtThumbnailUrl": "/api/v1/courts/1/thumbnail",
			        "participationFee": 8000,
			        "paymentAmount": 9000,
			        "minNtrp": 2.5,
			        "maxNtrp": 3.5,
			        "currentParticipantCount": 2,
			        "capacity": 2,
			        "sameGenderOnly": true,
			        "hostGender": "FEMALE",
			        "ranked": false
			      }
			    }],
			    "page": 0,
			    "size": 20,
			    "hasNext": false,
			    "totalElements": 1
			  }
			}
			""";

	static final String PAST_LIST = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "items": [{
			      "result": "COMPLETED",
			      "hosted": false,
			      "applicationId": 31,
			      "match": {
			        "matchId": 42,
			        "matchStatus": "CONFIRMED",
			        "matchTypes": ["SINGLES"],
			        "startsAt": "2026-11-15T05:00:00Z",
			        "endsAt": "2026-11-15T07:00:00Z",
			        "courtName": "랠릿 데모 마포 코트",
			        "areaCode": "11440",
			        "areaName": "마포구",
			        "courtThumbnailUrl": "/api/v1/courts/1/thumbnail",
			        "participationFee": 8000,
			        "paymentAmount": 9000,
			        "minNtrp": 2.5,
			        "maxNtrp": 3.5,
			        "currentParticipantCount": 2,
			        "capacity": 2,
			        "sameGenderOnly": true,
			        "hostGender": "FEMALE",
			        "ranked": false
			      }
			    }],
			    "page": 0,
			    "size": 20,
			    "hasNext": false,
			    "totalElements": 1
			  }
			}
			""";

	static final String EMPTY_LIST = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {"items": [], "page": 0, "size": 20, "hasNext": false, "totalElements": 0}
			}
			""";

	static final String DETAIL = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "matchId": 42,
			    "matchStatus": "RECRUITING",
			    "matchTypes": ["SINGLES"],
			    "startsAt": "2026-11-15T05:00:00Z",
			    "endsAt": "2026-11-15T07:00:00Z",
			    "participationFee": 8000,
			    "paymentAmount": 9000,
			    "minNtrp": 2.5,
			    "maxNtrp": 3.5,
			    "currentParticipantCount": 1,
			    "capacity": 2,
			    "sameGenderOnly": true,
			    "hostGender": "FEMALE",
			    "ranked": false,
			    "recruitmentDeadline": "2026-11-15T03:00:00Z",
			    "recruitmentOpen": true,
			    "canApply": true,
			    "applicationBlockReason": null,
			    "myApplicationStatus": null,
			    "maleRecruitCount": 0,
			    "femaleRecruitCount": 1,
			    "preferredAgeGroups": [],
			    "court": {
			      "courtId": 1,
			      "name": "랠릿 데모 마포 코트",
			      "address": "서울특별시 마포구 (가상 코트)",
			      "courtNumber": "1",
			      "latitude": 37.555000,
			      "longitude": 126.910000,
			      "thumbnailUrl": "/api/v1/courts/1/thumbnail",
			      "kakaoPlaceId": "8152837"
			    },
			    "host": {
			      "userId": 7,
			      "nickname": "랠릿조회데모호스트",
			      "experienceYears": 2,
			      "profileImageUrl": null
			    },
			    "participants": [{
			      "userId": 7,
			      "nickname": "랠릿조회데모호스트",
			      "profileImageUrl": null,
			      "experienceYears": 2,
			      "ntrp": 3.0,
			      "host": true
			    }]
			  }
			}
			""";

	static final String CONFIRMED_DETAIL = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "matchId": 42,
			    "matchStatus": "CONFIRMED",
			    "matchTypes": ["SINGLES"],
			    "startsAt": "2026-11-15T05:00:00Z",
			    "endsAt": "2026-11-15T07:00:00Z",
			    "participationFee": 8000,
			    "paymentAmount": 9000,
			    "minNtrp": 2.5,
			    "maxNtrp": 3.5,
			    "currentParticipantCount": 2,
			    "capacity": 2,
			    "sameGenderOnly": true,
			    "hostGender": "FEMALE",
			    "ranked": false,
			    "recruitmentDeadline": "2026-11-15T03:00:00Z",
			    "recruitmentOpen": false,
			    "canApply": false,
			    "applicationBlockReason": "MATCH_RECRUITMENT_CLOSED",
			    "myApplicationStatus": "CONFIRMED",
			    "maleRecruitCount": 0,
			    "femaleRecruitCount": 1,
			    "preferredAgeGroups": [],
			    "court": {
			      "courtId": 1,
			      "name": "랠릿 데모 마포 코트",
			      "address": "서울특별시 마포구 (가상 코트)",
			      "courtNumber": "1",
			      "latitude": 37.555000,
			      "longitude": 126.910000,
			      "thumbnailUrl": "/api/v1/courts/1/thumbnail",
			      "kakaoPlaceId": "8152837"
			    },
			    "host": {
			      "userId": 7,
			      "nickname": "랠릿조회데모호스트",
			      "experienceYears": 2,
			      "profileImageUrl": null
			    },
			    "participants": [{
			      "userId": 7,
			      "nickname": "랠릿조회데모호스트",
			      "profileImageUrl": null,
			      "experienceYears": 2,
			      "ntrp": 3.0,
			      "host": true
			    }, {
			      "userId": 12,
			      "nickname": "랠릿데모참가자1",
			      "profileImageUrl": null,
			      "experienceYears": 1,
			      "ntrp": 2.5,
			      "host": false
			    }]
			  }
			}
			""";

	static final String STARTED_DETAIL = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "matchId": 42,
			    "matchStatus": "RECRUITING",
			    "matchTypes": ["MIXED_DOUBLES"],
			    "startsAt": "2026-11-15T05:00:00Z",
			    "endsAt": "2026-11-15T07:00:00Z",
			    "participationFee": 8000,
			    "paymentAmount": 9000,
			    "minNtrp": 2.5,
			    "maxNtrp": 3.5,
			    "currentParticipantCount": 3,
			    "capacity": 4,
			    "sameGenderOnly": false,
			    "hostGender": null,
			    "ranked": false,
			    "recruitmentDeadline": "2026-11-15T03:00:00Z",
			    "recruitmentOpen": false,
			    "canApply": false,
			    "applicationBlockReason": "MATCH_RECRUITMENT_CLOSED",
			    "myApplicationStatus": null,
			    "maleRecruitCount": 2,
			    "femaleRecruitCount": 1,
			    "preferredAgeGroups": [],
			    "court": {
			      "courtId": 1,
			      "name": "랠릿 데모 마포 코트",
			      "address": "서울특별시 마포구 (가상 코트)",
			      "courtNumber": "1",
			      "latitude": 37.555000,
			      "longitude": 126.910000,
			      "thumbnailUrl": "/api/v1/courts/1/thumbnail",
			      "kakaoPlaceId": "8152837"
			    },
			    "host": {
			      "userId": 7,
			      "nickname": "랠릿조회데모호스트",
			      "experienceYears": 2,
			      "profileImageUrl": null
			    },
			    "participants": [{
			      "userId": 7,
			      "nickname": "랠릿조회데모호스트",
			      "profileImageUrl": null,
			      "experienceYears": 2,
			      "ntrp": 3.0,
			      "host": true
			    }, {
			      "userId": 12,
			      "nickname": "랠릿데모참가자1",
			      "profileImageUrl": null,
			      "experienceYears": 1,
			      "ntrp": 2.5,
			      "host": false
			    }, {
			      "userId": 15,
			      "nickname": "랠릿데모참가자2",
			      "profileImageUrl": null,
			      "experienceYears": 3,
			      "ntrp": 3.5,
			      "host": false
			    }]
			  }
			}
			""";

	static final String CANCELED_DETAIL = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "matchId": 42,
			    "matchStatus": "CANCELED",
			    "matchTypes": ["SINGLES"],
			    "startsAt": "2026-11-15T05:00:00Z",
			    "endsAt": "2026-11-15T07:00:00Z",
			    "participationFee": 8000,
			    "paymentAmount": 9000,
			    "minNtrp": 2.5,
			    "maxNtrp": 3.5,
			    "currentParticipantCount": 1,
			    "capacity": 2,
			    "sameGenderOnly": true,
			    "hostGender": "FEMALE",
			    "ranked": false,
			    "recruitmentDeadline": "2026-11-15T03:00:00Z",
			    "recruitmentOpen": false,
			    "canApply": false,
			    "applicationBlockReason": "MATCH_RECRUITMENT_CLOSED",
			    "myApplicationStatus": null,
			    "maleRecruitCount": 0,
			    "femaleRecruitCount": 1,
			    "preferredAgeGroups": [],
			    "court": {
			      "courtId": 1,
			      "name": "랠릿 데모 마포 코트",
			      "address": "서울특별시 마포구 (가상 코트)",
			      "courtNumber": "1",
			      "latitude": 37.555000,
			      "longitude": 126.910000,
			      "thumbnailUrl": "/api/v1/courts/1/thumbnail",
			      "kakaoPlaceId": "8152837"
			    },
			    "host": {
			      "userId": 7,
			      "nickname": "랠릿조회데모호스트",
			      "experienceYears": 2,
			      "profileImageUrl": null
			    },
			    "participants": [{
			      "userId": 7,
			      "nickname": "랠릿조회데모호스트",
			      "profileImageUrl": null,
			      "experienceYears": 2,
			      "ntrp": 3.0,
			      "host": true
			    }]
			  }
			}
			""";

	static final String BAD_REQUEST =
			"{\"isSuccess\":false,\"code\":\"COMMON400\",\"message\":\"잘못된 요청입니다.\"}";
	static final String INVALID_TIME_RANGE =
			"{\"isSuccess\":false,\"code\":\"MATCH_INVALID_TIME_RANGE\",\"message\":\"조회 시작 시간은 종료 시간보다 빨라야 합니다.\"}";
	static final String INVALID_SEARCH_AREA =
			"{\"isSuccess\":false,\"code\":\"MATCH_INVALID_SEARCH_AREA\",\"message\":\"지원하지 않는 자치구가 포함되어 있습니다.\"}";
	static final String INVALID_SEARCH_NTRP = """
			{"isSuccess":false,"code":"MATCH_INVALID_SEARCH_NTRP",
			"message":"검색 NTRP는 1.0부터 4.0+까지 0.5 단위로 최솟값과 최댓값을 순서대로 입력해 주세요."}
			""";
	static final String PAGE_OUT_OF_RANGE =
			"{\"isSuccess\":false,\"code\":\"MATCH_PAGE_OUT_OF_RANGE\",\"message\":\"요청한 페이지가 매치 목록의 범위를 벗어났습니다.\"}";
	static final String UNAUTHORIZED =
			"{\"isSuccess\":false,\"code\":\"AUTH401\",\"message\":\"인증이 필요합니다.\"}";
	static final String ONBOARDING_REQUIRED =
			"{\"isSuccess\":false,\"code\":\"MATCH_ONBOARDING_REQUIRED\",\"message\":\"온보딩을 완료한 회원만 매치를 조회할 수 있습니다.\"}";
	static final String MATCH_NOT_FOUND =
			"{\"isSuccess\":false,\"code\":\"MATCH_NOT_FOUND\",\"message\":\"매치를 찾을 수 없습니다.\"}";
	static final String SERVICE_UNAVAILABLE =
			"{\"isSuccess\":false,\"code\":\"COMMON503\",\"message\":\"잠시 후 다시 시도해 주세요.\"}";
}
