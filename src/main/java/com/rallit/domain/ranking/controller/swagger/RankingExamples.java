package com.rallit.domain.ranking.controller.swagger;

final class RankingExamples {

	static final String LIST = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "startDate": "2027-01-01",
			    "endDate": "2027-01-31",
			    "remainingDays": 3,
			    "players": {
			      "items": [
			        { "rank": 1, "rankChange": 1, "userId": 12, "nickname": "하린", "profileImageUrl": "/api/v1/users/12/profile-image", "ntrp": "3.5", "wins": 4, "draws": 0, "losses": 1, "matchCount": 5, "points": 17 },
			        { "rank": 2, "rankChange": -1, "userId": 7, "nickname": "도윤", "profileImageUrl": null, "ntrp": "4.0+", "wins": 3, "draws": 0, "losses": 0, "matchCount": 3, "points": 12 },
			        { "rank": 2, "rankChange": 0, "userId": 31, "nickname": "서아", "profileImageUrl": null, "ntrp": "3.0", "wins": 2, "draws": 1, "losses": 1, "matchCount": 5, "points": 12 }
			      ],
			      "page": 0,
			      "size": 3,
			      "hasNext": true,
			      "totalElements": 13
			    },
			    "nearMe": [
			      { "rank": 11, "rankChange": 0, "userId": 5, "nickname": "지호", "profileImageUrl": null, "ntrp": "2.5", "wins": 2, "draws": 1, "losses": 1, "matchCount": 4, "points": 11 },
			      { "rank": 12, "rankChange": 0, "userId": 1, "nickname": "예림", "profileImageUrl": "/api/v1/users/1/profile-image", "ntrp": "3.0", "wins": 2, "draws": 0, "losses": 1, "matchCount": 3, "points": 9 },
			      { "rank": 13, "rankChange": null, "userId": 9, "nickname": "민수", "profileImageUrl": null, "ntrp": "2.0", "wins": 0, "draws": 0, "losses": 0, "matchCount": 0, "points": -3 }
			    ]
			  }
			}
			""";

	static final String EMPTY_LIST = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "startDate": "2027-01-04",
			    "endDate": "2027-01-10",
			    "remainingDays": 6,
			    "players": { "items": [], "page": 0, "size": 3, "hasNext": false, "totalElements": 0 },
			    "nearMe": []
			  }
			}
			""";

	static final String MINE = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": { "rank": 12, "rankChange": 0, "points": 9, "wins": 2, "draws": 0, "losses": 1, "winRate": 67, "matchCount": 3, "pointsToNextRank": 2 }
			}
			""";

	static final String PLAYER = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": { "rank": 1, "rankChange": 3, "points": 9, "wins": 2, "draws": 0, "losses": 1, "winRate": 67, "matchCount": 3, "pointsToNextRank": null }
			}
			""";

	static final String UNRANKED = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": { "rank": null, "rankChange": null, "points": 0, "wins": 0, "draws": 0, "losses": 0, "winRate": null, "matchCount": 0, "pointsToNextRank": null }
			}
			""";

	static final String PREVIOUS = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "startDate": "2027-01-04",
			    "endDate": "2027-01-10",
			    "winner": { "userId": 12, "nickname": "하린", "points": 16 },
			    "me": { "rank": 12, "points": 7 }
			  }
			}
			""";

	static final String NO_PREVIOUS = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": { "startDate": "2027-01-04", "endDate": "2027-01-10", "winner": null, "me": null }
			}
			""";

	static final String UNAUTHORIZED =
			"{\"isSuccess\":false,\"code\":\"AUTH401\",\"message\":\"인증이 필요합니다.\"}";

	private RankingExamples() {
	}
}
