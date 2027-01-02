package com.rallit.domain.match.controller.swagger;

final class MatchProposalExamples {
	private MatchProposalExamples() {
	}

	static final String PROPOSED = """
			{
			  "isSuccess": true,
			  "code": "COMMON201",
			  "message": "생성되었습니다.",
			  "result": {
			    "proposalId": 71,
			    "matchId": 42,
			    "proposalStatus": "PENDING",
			    "replyDueAt": "2026-12-25T07:30:00Z"
			  }
			}
			""";
	static final String ACCEPTED = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "proposalId": 71,
			    "matchId": 42,
			    "proposalStatus": "ACCEPTED",
			    "applicationId": 305,
			    "applicationStatus": "PAYMENT_PENDING",
			    "paymentDueAt": "2026-12-25T07:30:00Z"
			  }
			}
			""";
	static final String REJECTED = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "proposalId": 71,
			    "matchId": 42,
			    "proposalStatus": "REJECTED",
			    "replyDueAt": "2026-12-25T07:30:00Z"
			  }
			}
			""";
	static final String REJECTION_CANCELED = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "proposalId": 71,
			    "matchId": 42,
			    "proposalStatus": "PENDING",
			    "replyDueAt": "2026-12-25T07:30:00Z"
			  }
			}
			""";
	static final String RECEIVED = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "items": [{
			      "proposalId": 71,
			      "proposalStatus": "PENDING",
			      "message": "캔볼 포함입니다",
			      "replyDueAt": "2026-12-25T07:30:00Z",
			      "proposer": {
			        "userId": 7,
			        "nickname": "테니스초보",
			        "profileImageUrl": "/api/v1/users/7/profile-image",
			        "gender": "FEMALE",
			        "ntrp": 2.0,
			        "ageGroup": "TWENTIES",
			        "experienceYears": 3
			      },
			      "match": {
			        "matchId": 42,
			        "matchStatus": "RECRUITING",
			        "matchTypes": ["SINGLES"],
			        "startsAt": "2026-12-27T05:00:00Z",
			        "endsAt": "2026-12-27T07:00:00Z",
			        "courtName": "반포종합운동장",
			        "areaCode": "11650",
			        "areaName": "서초구",
			        "courtThumbnailUrl": null,
			        "participationFee": 10000,
			        "paymentAmount": 11000,
			        "minNtrp": null,
			        "maxNtrp": null,
			        "currentParticipantCount": 1,
			        "capacity": 2,
			        "sameGenderOnly": false,
			        "hostGender": null,
			        "ranked": true
			      },
			      "participants": [{"userId": 7, "profileImageUrl": "/api/v1/users/7/profile-image"}]
			    }],
			    "page": 0,
			    "size": 20,
			    "hasNext": false,
			    "totalElements": 1
			  }
			}
			""";
	static final String SENT = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "items": [{
			      "proposalId": 71,
			      "proposalStatus": "PENDING",
			      "message": "캔볼 포함입니다",
			      "replyDueAt": "2026-12-25T07:30:00Z",
			      "recipient": {
			        "userId": 12,
			        "nickname": "랠리메이트",
			        "profileImageUrl": "/api/v1/users/12/profile-image",
			        "gender": "MALE",
			        "ntrp": 2.0,
			        "ageGroup": "TWENTIES",
			        "experienceYears": 3
			      },
			      "match": {
			        "matchId": 42,
			        "matchStatus": "RECRUITING",
			        "matchTypes": ["SINGLES"],
			        "startsAt": "2026-12-27T05:00:00Z",
			        "endsAt": "2026-12-27T07:00:00Z",
			        "courtName": "반포종합운동장",
			        "areaCode": "11650",
			        "areaName": "서초구",
			        "courtThumbnailUrl": null,
			        "participationFee": 10000,
			        "paymentAmount": 11000,
			        "minNtrp": null,
			        "maxNtrp": null,
			        "currentParticipantCount": 1,
			        "capacity": 2,
			        "sameGenderOnly": false,
			        "hostGender": null,
			        "ranked": true
			      }
			    }],
			    "page": 0,
			    "size": 20,
			    "hasNext": false,
			    "totalElements": 1
			  }
			}
			""";
	static final String PROPOSAL_MATCH_REQUIRED =
			"{\"isSuccess\":false,\"code\":\"PROPOSAL_MATCH_REQUIRED\",\"message\":\"내가 연 매치와 새로 입력한 경기 중 하나로만 제안해 주세요.\"}";
	static final String PROPOSAL_TO_SELF =
			"{\"isSuccess\":false,\"code\":\"PROPOSAL_TO_SELF\",\"message\":\"본인에게는 경기를 제안할 수 없습니다.\"}";
	static final String ONBOARDING_REQUIRED =
			"{\"isSuccess\":false,\"code\":\"MATCH_ONBOARDING_REQUIRED\",\"message\":\"온보딩을 완료해야 경기를 제안할 수 있습니다.\"}";
	static final String MATCH_NOT_HOST =
			"{\"isSuccess\":false,\"code\":\"MATCH_NOT_HOST\",\"message\":\"내가 연 매치로만 경기를 제안할 수 있습니다.\"}";
	static final String GENDER_NOT_RECRUITED =
			"{\"isSuccess\":false,\"code\":\"GENDER_NOT_RECRUITED\",\"message\":\"모집 대상 성별이 아닙니다.\"}";
	static final String USER_NOT_FOUND =
			"{\"isSuccess\":false,\"code\":\"USER_NOT_FOUND\",\"message\":\"회원을 찾을 수 없습니다.\"}";
	static final String RECIPIENT_NOT_ACCEPTING_PROPOSALS =
			"{\"isSuccess\":false,\"code\":\"RECIPIENT_NOT_ACCEPTING_PROPOSALS\",\"message\":\"지금 경기 제안을 받지 않는 회원입니다.\"}";
	static final String PROPOSAL_DUPLICATED =
			"{\"isSuccess\":false,\"code\":\"PROPOSAL_DUPLICATED\",\"message\":\"이미 이 매치로 제안한 회원입니다.\"}";
	static final String PROPOSAL_REJECTED =
			"{\"isSuccess\":false,\"code\":\"PROPOSAL_REJECTED\",\"message\":\"제안을 거절한 회원에게는 같은 매치로 다시 제안할 수 없습니다.\"}";
	static final String PROPOSAL_NOT_FOUND =
			"{\"isSuccess\":false,\"code\":\"PROPOSAL_NOT_FOUND\",\"message\":\"받은 제안을 찾을 수 없습니다.\"}";
	static final String PROPOSAL_EXPIRED =
			"{\"isSuccess\":false,\"code\":\"PROPOSAL_EXPIRED\",\"message\":\"이미 만료된 제안입니다.\"}";
	static final String PROPOSAL_NOT_PENDING =
			"{\"isSuccess\":false,\"code\":\"PROPOSAL_NOT_PENDING\",\"message\":\"이미 답장한 제안입니다.\"}";
	static final String PROPOSAL_NOT_REJECTED =
			"{\"isSuccess\":false,\"code\":\"PROPOSAL_NOT_REJECTED\",\"message\":\"거절한 제안만 되돌릴 수 있습니다.\"}";
	static final String RECIPIENT_ALREADY_APPLIED =
			"{\"isSuccess\":false,\"code\":\"RECIPIENT_ALREADY_APPLIED\",\"message\":\"이 매치에 이미 신청했거나 참가 중인 회원입니다.\"}";
	static final String RECRUITMENT_FULL =
			"{\"isSuccess\":false,\"code\":\"RECRUITMENT_FULL\",\"message\":\"해당 성별의 모집 인원이 모두 찼습니다.\"}";
	static final String APPLICATION_DUPLICATED =
			"{\"isSuccess\":false,\"code\":\"APPLICATION_DUPLICATED\",\"message\":\"이미 진행 중인 참가 신청이 있습니다.\"}";
	static final String APPLICATION_REJECTED =
			"{\"isSuccess\":false,\"code\":\"APPLICATION_REJECTED\",\"message\":\"호스트가 거절한 매치에는 다시 신청할 수 없습니다.\"}";
	static final String MATCH_CANCELED =
			"{\"isSuccess\":false,\"code\":\"MATCH_CANCELED\",\"message\":\"호스트가 취소한 매치입니다.\"}";
	static final String MATCH_DUPLICATED =
			"{\"isSuccess\":false,\"code\":\"MATCH_DUPLICATED\",\"message\":\"같은 코트 번호에 시간이 겹치는 매치를 이미 개설했습니다.\"}";
}
