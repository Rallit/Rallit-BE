package com.rallit.domain.match.controller.swagger;

final class MatchResultExamples {
	private MatchResultExamples() {
	}

	static final String OPEN = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "matchId": 12,
			    "ranked": true,
			    "status": "OPEN",
			    "voidReason": null,
			    "resultConfirmAt": "2027-01-03T08:00:00Z",
			    "players": [
			      { "userId": 1, "nickname": "예림", "profileImageUrl": "/api/v1/users/1/profile-image", "wins": 2, "losses": 0, "outcome": "WIN", "points": 4 },
			      { "userId": 2, "nickname": "민수", "profileImageUrl": null, "wins": 0, "losses": 2, "outcome": "LOSS", "points": 1 },
			      { "userId": 3, "nickname": "지호", "profileImageUrl": null, "wins": 0, "losses": 0, "outcome": "NO_SHOW", "points": -3 }
			    ],
			    "games": [
			      { "gameId": 31, "version": 0, "winnerUserIds": [1], "loserUserIds": [2], "forfeitUserIds": [], "winnerScore": 6, "loserScore": 4, "lastModifiedByUserId": 1 },
			      { "gameId": 32, "version": 2, "winnerUserIds": [1], "loserUserIds": [2], "forfeitUserIds": [2], "winnerScore": null, "loserScore": null, "lastModifiedByUserId": 2 }
			    ],
			    "report": { "count": 0, "requiredCount": 3, "reportedByMe": false, "closesAt": "2027-01-10T08:00:00Z" }
			  }
			}
			""";
	static final String ATTENDED = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "matchId": 12,
			    "ranked": true,
			    "status": "OPEN",
			    "voidReason": null,
			    "resultConfirmAt": "2027-01-03T08:00:00Z",
			    "players": [
			      { "userId": 1, "nickname": "예림", "profileImageUrl": "/api/v1/users/1/profile-image", "wins": 2, "losses": 0, "outcome": "WIN", "points": 4 },
			      { "userId": 2, "nickname": "민수", "profileImageUrl": null, "wins": 0, "losses": 2, "outcome": "LOSS", "points": 1 },
			      { "userId": 3, "nickname": "지호", "profileImageUrl": null, "wins": 0, "losses": 0, "outcome": "ATTENDED", "points": 1 }
			    ],
			    "games": [
			      { "gameId": 31, "version": 0, "winnerUserIds": [1], "loserUserIds": [2], "forfeitUserIds": [], "winnerScore": 6, "loserScore": 4, "lastModifiedByUserId": 1 },
			      { "gameId": 32, "version": 2, "winnerUserIds": [1], "loserUserIds": [2], "forfeitUserIds": [2], "winnerScore": null, "loserScore": null, "lastModifiedByUserId": 2 }
			    ],
			    "report": { "count": 0, "requiredCount": 3, "reportedByMe": false, "closesAt": "2027-01-10T08:00:00Z" }
			  }
			}
			""";
	static final String EMPTY = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "matchId": 12,
			    "ranked": true,
			    "status": "OPEN",
			    "voidReason": null,
			    "resultConfirmAt": "2027-01-03T08:00:00Z",
			    "players": [
			      { "userId": 1, "nickname": "예림", "profileImageUrl": null, "wins": 0, "losses": 0, "outcome": null, "points": 0 },
			      { "userId": 2, "nickname": "민수", "profileImageUrl": null, "wins": 0, "losses": 0, "outcome": null, "points": 0 }
			    ],
			    "games": [],
			    "report": { "count": 0, "requiredCount": 2, "reportedByMe": false, "closesAt": "2027-01-10T08:00:00Z" }
			  }
			}
			""";
	static final String VOID = """
			{
			  "isSuccess": true,
			  "code": "COMMON200",
			  "message": "성공입니다.",
			  "result": {
			    "matchId": 12,
			    "ranked": true,
			    "status": "VOID",
			    "voidReason": "REPORTED",
			    "resultConfirmAt": "2027-01-03T08:00:00Z",
			    "players": [
			      { "userId": 1, "nickname": "예림", "profileImageUrl": null, "wins": 0, "losses": 0, "outcome": null, "points": 0 },
			      { "userId": 2, "nickname": "민수", "profileImageUrl": null, "wins": 0, "losses": 0, "outcome": null, "points": 0 }
			    ],
			    "games": [
			      { "gameId": 31, "version": 0, "winnerUserIds": [1], "loserUserIds": [2], "forfeitUserIds": [], "winnerScore": 6, "loserScore": 4, "lastModifiedByUserId": 1 }
			    ],
			    "report": { "count": 2, "requiredCount": 2, "reportedByMe": true, "closesAt": "2027-01-10T08:00:00Z" }
			  }
			}
			""";
	static final String GAME_ADDED = """
			{
			  "isSuccess": true,
			  "code": "COMMON201",
			  "message": "생성되었습니다.",
			  "result": {
			    "matchId": 12,
			    "ranked": true,
			    "status": "OPEN",
			    "voidReason": null,
			    "resultConfirmAt": "2027-01-03T08:00:00Z",
			    "players": [
			      { "userId": 1, "nickname": "예림", "profileImageUrl": null, "wins": 1, "losses": 0, "outcome": "WIN", "points": 4 },
			      { "userId": 2, "nickname": "민수", "profileImageUrl": null, "wins": 0, "losses": 1, "outcome": "LOSS", "points": 1 }
			    ],
			    "games": [
			      { "gameId": 31, "version": 0, "winnerUserIds": [1], "loserUserIds": [2], "forfeitUserIds": [], "winnerScore": 6, "loserScore": 4, "lastModifiedByUserId": 1 }
			    ],
			    "report": { "count": 0, "requiredCount": 2, "reportedByMe": false, "closesAt": "2027-01-10T08:00:00Z" }
			  }
			}
			""";
	static final String REPORTED = """
			{
			  "isSuccess": true,
			  "code": "COMMON201",
			  "message": "생성되었습니다.",
			  "result": {
			    "matchId": 12,
			    "ranked": true,
			    "status": "CONFIRMED",
			    "voidReason": null,
			    "resultConfirmAt": "2027-01-03T08:00:00Z",
			    "players": [
			      { "userId": 1, "nickname": "예림", "profileImageUrl": null, "wins": 1, "losses": 0, "outcome": "WIN", "points": 4 },
			      { "userId": 2, "nickname": "민수", "profileImageUrl": null, "wins": 0, "losses": 1, "outcome": "LOSS", "points": 1 }
			    ],
			    "games": [
			      { "gameId": 31, "version": 0, "winnerUserIds": [1], "loserUserIds": [2], "forfeitUserIds": [], "winnerScore": 6, "loserScore": 4, "lastModifiedByUserId": 1 }
			    ],
			    "report": { "count": 1, "requiredCount": 2, "reportedByMe": true, "closesAt": "2027-01-10T08:00:00Z" }
			  }
			}
			""";

	static final String GAME_WINNER_REQUIRED =
			"{\"isSuccess\":false,\"code\":\"GAME_WINNER_REQUIRED\",\"message\":\"이긴 사람을 1명 이상 선택해 주세요.\"}";
	static final String GAME_LOSER_REQUIRED =
			"{\"isSuccess\":false,\"code\":\"GAME_LOSER_REQUIRED\",\"message\":\"진 사람이나 기권한 사람을 1명 이상 선택해 주세요.\"}";
	static final String GAME_SIDE_CONFLICT = """
			{"isSuccess":false,"code":"GAME_SIDE_CONFLICT",
			"message":"이긴 쪽에 고른 사람은 진 쪽이나 기권에 함께 고를 수 없습니다."}
			""";
	static final String PLAYER_NOT_IN_MATCH =
			"{\"isSuccess\":false,\"code\":\"PLAYER_NOT_IN_MATCH\",\"message\":\"이 매치에 참가한 사람만 선택할 수 있습니다.\"}";
	static final String REPORT_DETAIL_REQUIRED = """
			{"isSuccess":false,"code":"REPORT_DETAIL_REQUIRED",
			"message":"기타를 선택하면 신고 내용을 10자 이상 100자 이하로 입력해 주세요."}
			""";
	static final String ATTENDANCE_SELF_NOT_ALLOWED =
			"{\"isSuccess\":false,\"code\":\"ATTENDANCE_SELF_NOT_ALLOWED\",\"message\":\"본인의 참석 여부는 바꿀 수 없습니다.\"}";
	static final String GAME_NOT_FOUND = """
			{"isSuccess":false,"code":"GAME_NOT_FOUND",
			"message":"게임 기록을 찾을 수 없습니다. 다른 참가자가 이미 삭제했을 수 있습니다."}
			""";
	static final String MATCH_NOT_ENDED =
			"{\"isSuccess\":false,\"code\":\"MATCH_NOT_ENDED\",\"message\":\"경기가 끝난 뒤에 결과를 입력할 수 있습니다.\"}";
	static final String RESULT_INPUT_CLOSED =
			"{\"isSuccess\":false,\"code\":\"RESULT_INPUT_CLOSED\",\"message\":\"결과가 확정되어 더 이상 수정할 수 없습니다.\"}";
	static final String GAME_ALREADY_MODIFIED = """
			{"isSuccess":false,"code":"GAME_ALREADY_MODIFIED",
			"message":"다른 참가자가 먼저 수정했습니다. 최신 기록을 확인해 주세요."}
			""";
	static final String RESULT_NOT_CONFIRMED =
			"{\"isSuccess\":false,\"code\":\"RESULT_NOT_CONFIRMED\",\"message\":\"결과가 확정된 뒤에 신고할 수 있습니다.\"}";
	static final String RESULT_VOID =
			"{\"isSuccess\":false,\"code\":\"RESULT_VOID\",\"message\":\"이미 무효 처리된 결과입니다.\"}";
	static final String RESULT_ALREADY_REPORTED =
			"{\"isSuccess\":false,\"code\":\"RESULT_ALREADY_REPORTED\",\"message\":\"이미 신고한 결과입니다.\"}";
	static final String REPORT_CLOSED =
			"{\"isSuccess\":false,\"code\":\"REPORT_CLOSED\",\"message\":\"신고 기간이 지났습니다.\"}";
}
