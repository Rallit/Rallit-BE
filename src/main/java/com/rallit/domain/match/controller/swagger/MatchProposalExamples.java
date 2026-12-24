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
	static final String PROPOSAL_MATCH_REQUIRED =
			"{\"isSuccess\":false,\"code\":\"PROPOSAL_MATCH_REQUIRED\",\"message\":\"내가 연 매치와 새로 입력한 경기 중 하나로만 제안해 주세요.\"}";
	static final String PROPOSAL_TO_SELF =
			"{\"isSuccess\":false,\"code\":\"PROPOSAL_TO_SELF\",\"message\":\"본인에게는 경기를 제안할 수 없습니다.\"}";
	static final String ONBOARDING_REQUIRED =
			"{\"isSuccess\":false,\"code\":\"MATCH_ONBOARDING_REQUIRED\",\"message\":\"온보딩을 완료해야 경기를 제안할 수 있습니다.\"}";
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
	static final String RECIPIENT_ALREADY_APPLIED =
			"{\"isSuccess\":false,\"code\":\"RECIPIENT_ALREADY_APPLIED\",\"message\":\"이 매치에 이미 신청했거나 참가 중인 회원입니다.\"}";
	static final String RECRUITMENT_FULL =
			"{\"isSuccess\":false,\"code\":\"RECRUITMENT_FULL\",\"message\":\"해당 성별의 모집 인원이 모두 찼습니다.\"}";
	static final String MATCH_DUPLICATED =
			"{\"isSuccess\":false,\"code\":\"MATCH_DUPLICATED\",\"message\":\"같은 코트 번호에 시간이 겹치는 매치를 이미 개설했습니다.\"}";
}
