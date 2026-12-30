package com.rallit.domain.match.controller.swagger;

import com.rallit.domain.match.dto.request.MatchGameRequest;
import com.rallit.domain.match.dto.request.MatchResultReportRequest;
import com.rallit.domain.match.dto.response.MatchResultResponse;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.security.authentication.UserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "경기 결과", description = "경기가 끝난 뒤 참가자가 함께 결과를 입력하고, 확정된 결과를 신고하는 API입니다.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
		description = "서비스 Bearer 토큰 누락, 만료 또는 인증 실패",
		content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
				schema = @Schema(implementation = ApiResponse.class),
				examples = @ExampleObject(name = "인증 필요", value = MatchDiscoveryExamples.UNAUTHORIZED))))
public interface MatchResultSwagger {

	@Operation(summary = "경기 결과 조회",
			description = """
					경기 결과 입력(MCH-05-01, MCH-05-03, MCH-05-04)과 결과 확정(MCH-05-05, MCH-05-07, MCH-05-08) 화면에서 씁니다. 호스트와 확정된 참가자만 볼 수 있습니다.

					- 입력하고 고치는 API도 모두 이 응답을 돌려줍니다. 저장한 뒤 다시 조회하지 않아도 됩니다.
					- `status`가 `OPEN`이면 참가자 모두 고칠 수 있고, `resultConfirmAt`부터 `CONFIRMED`나 `VOID`가 되어 고칠 수 없습니다.
					- 게임을 한 번이라도 이기거나 진 사람은 이긴 수와 진 수를 견주어 승, 무, 패가 됩니다. 기권한 게임은 진 게임으로 세고,
					  기록된 게임이 모두 기권이면 기권패입니다.
					- 랭킹 매치의 포인트는 승 4, 무 2, 패 1, 참석 1, 기권패 -3, 노쇼 -3입니다. 게임이 하나라도 있는데 이름이 없는 사람은
					  노쇼이고, 다른 참가자가 참석으로 바꾸면 참석입니다.
					- 게임이 하나도 없거나 무효면 모두 `outcome`은 null, `points`는 0입니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = {
								@ExampleObject(name = "입력 중", value = MatchResultExamples.OPEN),
								@ExampleObject(name = "게임 없음", value = MatchResultExamples.EMPTY),
								@ExampleObject(name = "신고로 무효", value = MatchResultExamples.VOID)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "없는 매치이거나, 취소된 매치이거나, 내가 참가하지 않은 매치이거나, 나 말고 참가한 사람이 없는 매치입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "볼 수 없는 매치", value = MatchDiscoveryExamples.MATCH_NOT_FOUND))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "경기가 아직 끝나지 않았습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "경기 종료 전", value = MatchResultExamples.MATCH_NOT_ENDED)))
	})
	ResponseEntity<ApiResponse<MatchResultResponse>> find(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "매치 ID") Long matchId);

	@Operation(summary = "게임 추가",
			description = """
					게임 추가 시트(MCH-05-02)의 [추가하기]에서 씁니다. 참가자는 누구나 추가할 수 있습니다.

					- 이긴 쪽과 진 쪽에 1명 이상씩 고릅니다. 기권한 사람은 진 쪽입니다.
					- 참가자가 2명이면 `forfeitUserIds`에 기권한 사람만 보내도 됩니다. 상대가 이긴 쪽이 됩니다.
					- 스코어는 비워도 되고, 승패와 맞는지는 확인하지 않습니다.
					- 같은 요청을 두 번 보내면 게임이 두 개 생깁니다. 응답을 받지 못했으면 다시 보내기 전에 결과를 조회합니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "추가 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "추가", value = MatchResultExamples.GAME_ADDED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "이긴 사람이나 진 사람이 없거나, 한 사람을 양쪽에 골랐거나, 참가자가 아니거나, 스코어가 0부터 99까지가 아닙니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = {
								@ExampleObject(name = "이긴 사람 없음", value = MatchResultExamples.GAME_WINNER_REQUIRED),
								@ExampleObject(name = "진 사람 없음", value = MatchResultExamples.GAME_LOSER_REQUIRED),
								@ExampleObject(name = "양쪽에 고름", value = MatchResultExamples.GAME_SIDE_CONFLICT),
								@ExampleObject(name = "참가자 아님", value = MatchResultExamples.PLAYER_NOT_IN_MATCH),
								@ExampleObject(name = "형식 오류", value = MatchDiscoveryExamples.BAD_REQUEST)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "없는 매치이거나, 취소된 매치이거나, 내가 참가하지 않은 매치이거나, 나 말고 참가한 사람이 없는 매치입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "볼 수 없는 매치", value = MatchDiscoveryExamples.MATCH_NOT_FOUND))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "경기가 아직 끝나지 않았거나, 경기 종료 72시간이 지나 입력이 마감됐습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = {
								@ExampleObject(name = "경기 종료 전", value = MatchResultExamples.MATCH_NOT_ENDED),
								@ExampleObject(name = "입력 마감", value = MatchResultExamples.RESULT_INPUT_CLOSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchResultResponse>> addGame(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "매치 ID") Long matchId,
			@Valid MatchGameRequest request);

	@Operation(summary = "게임 수정",
			description = """
					게임 상세(MCH-05-03)의 [저장하기]에서 씁니다. 참가자는 누구나 다른 사람이 적은 게임도 고칠 수 있습니다.

					- 요청 본문은 게임 추가와 같고, 보낸 값으로 게임 전체를 바꿉니다.
					- `version`에는 화면에 보이는 게임의 값을 그대로 보냅니다. 그 사이 다른 참가자가 먼저 고쳤으면 409이고 저장하지 않습니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "수정 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "수정", value = MatchResultExamples.OPEN))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "게임 추가와 같거나, `version`이 없습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = {
								@ExampleObject(name = "이긴 사람 없음", value = MatchResultExamples.GAME_WINNER_REQUIRED),
								@ExampleObject(name = "진 사람 없음", value = MatchResultExamples.GAME_LOSER_REQUIRED),
								@ExampleObject(name = "양쪽에 고름", value = MatchResultExamples.GAME_SIDE_CONFLICT),
								@ExampleObject(name = "참가자 아님", value = MatchResultExamples.PLAYER_NOT_IN_MATCH),
								@ExampleObject(name = "형식 오류", value = MatchDiscoveryExamples.BAD_REQUEST)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "볼 수 없는 매치이거나, 이미 삭제한 게임입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = {
								@ExampleObject(name = "볼 수 없는 매치", value = MatchDiscoveryExamples.MATCH_NOT_FOUND),
								@ExampleObject(name = "이미 삭제한 게임", value = MatchResultExamples.GAME_NOT_FOUND)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "다른 참가자가 먼저 고쳤거나, 경기가 아직 끝나지 않았거나, 입력이 마감됐습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = {
								@ExampleObject(name = "먼저 수정됨", value = MatchResultExamples.GAME_ALREADY_MODIFIED),
								@ExampleObject(name = "경기 종료 전", value = MatchResultExamples.MATCH_NOT_ENDED),
								@ExampleObject(name = "입력 마감", value = MatchResultExamples.RESULT_INPUT_CLOSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchResultResponse>> editGame(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "매치 ID") Long matchId,
			@Parameter(description = "게임 ID") Long gameId,
			@Parameter(description = "화면에 보이는 게임의 `version`") long version,
			@Valid MatchGameRequest request);

	@Operation(summary = "게임 삭제",
			description = """
					게임 상세(MCH-05-03)의 [삭제]에서 씁니다. 참가자는 누구나 다른 사람이 적은 게임도 삭제할 수 있습니다.

					- `version`에는 화면에 보이는 게임의 값을 그대로 보냅니다. 그 사이 다른 참가자가 먼저 고쳤으면 409이고 삭제하지 않습니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "삭제 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "게임 없음", value = MatchResultExamples.EMPTY))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "`version`이 없습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "형식 오류", value = MatchDiscoveryExamples.BAD_REQUEST))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "볼 수 없는 매치이거나, 이미 삭제한 게임입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = {
								@ExampleObject(name = "볼 수 없는 매치", value = MatchDiscoveryExamples.MATCH_NOT_FOUND),
								@ExampleObject(name = "이미 삭제한 게임", value = MatchResultExamples.GAME_NOT_FOUND)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "다른 참가자가 먼저 고쳤거나, 경기가 아직 끝나지 않았거나, 입력이 마감됐습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = {
								@ExampleObject(name = "먼저 수정됨", value = MatchResultExamples.GAME_ALREADY_MODIFIED),
								@ExampleObject(name = "경기 종료 전", value = MatchResultExamples.MATCH_NOT_ENDED),
								@ExampleObject(name = "입력 마감", value = MatchResultExamples.RESULT_INPUT_CLOSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchResultResponse>> deleteGame(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "매치 ID") Long matchId,
			@Parameter(description = "게임 ID") Long gameId,
			@Parameter(description = "화면에 보이는 게임의 `version`") long version);

	@Operation(summary = "참석으로 바꾸기",
			description = """
					플레이어별 보기(MCH-05-04)에서 다른 참가자의 노쇼 배지를 눌러 참석으로 바꿀 때 씁니다. 랭킹 매치에서만 쓰고 본인은 바꿀 수 없습니다.

					- 게임에 이름이 없는 사람은 노쇼(-3) 대신 참석(1)이 됩니다. 게임에 이름이 있으면 게임 기록으로 판정합니다.
					- 이미 참석인 사람에게 다시 보내도 성공합니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "변경 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "변경", value = MatchResultExamples.OPEN))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "참가자가 아닌 회원입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "참가자 아님", value = MatchResultExamples.PLAYER_NOT_IN_MATCH))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
					description = "본인의 참석 여부를 바꾸려고 했습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "본인", value = MatchResultExamples.ATTENDANCE_SELF_NOT_ALLOWED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "없는 매치이거나, 취소된 매치이거나, 내가 참가하지 않은 매치이거나, 나 말고 참가한 사람이 없는 매치입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "볼 수 없는 매치", value = MatchDiscoveryExamples.MATCH_NOT_FOUND))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "랭킹 매치가 아니거나, 경기가 아직 끝나지 않았거나, 입력이 마감됐습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = {
								@ExampleObject(name = "랭킹 매치 아님", value = MatchResultExamples.ATTENDANCE_RANKED_ONLY),
								@ExampleObject(name = "경기 종료 전", value = MatchResultExamples.MATCH_NOT_ENDED),
								@ExampleObject(name = "입력 마감", value = MatchResultExamples.RESULT_INPUT_CLOSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchResultResponse>> markAttendance(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "매치 ID") Long matchId,
			@Parameter(description = "참석 여부를 바꿀 참가자의 회원 ID") Long userId);

	@Operation(summary = "참석 취소",
			description = """
					플레이어별 보기(MCH-05-04)에서 참석으로 바꾼 것을 되돌릴 때 씁니다. 랭킹 매치에서만 쓰고 본인은 바꿀 수 없습니다.

					- 참석으로 바꾸지 않은 사람에게 보내도 성공합니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "변경 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "변경", value = MatchResultExamples.OPEN))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "참가자가 아닌 회원입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "참가자 아님", value = MatchResultExamples.PLAYER_NOT_IN_MATCH))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
					description = "본인의 참석 여부를 바꾸려고 했습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "본인", value = MatchResultExamples.ATTENDANCE_SELF_NOT_ALLOWED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "없는 매치이거나, 취소된 매치이거나, 내가 참가하지 않은 매치이거나, 나 말고 참가한 사람이 없는 매치입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "볼 수 없는 매치", value = MatchDiscoveryExamples.MATCH_NOT_FOUND))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "랭킹 매치가 아니거나, 경기가 아직 끝나지 않았거나, 입력이 마감됐습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = {
								@ExampleObject(name = "랭킹 매치 아님", value = MatchResultExamples.ATTENDANCE_RANKED_ONLY),
								@ExampleObject(name = "경기 종료 전", value = MatchResultExamples.MATCH_NOT_ENDED),
								@ExampleObject(name = "입력 마감", value = MatchResultExamples.RESULT_INPUT_CLOSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchResultResponse>> unmarkAttendance(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "매치 ID") Long matchId,
			@Parameter(description = "참석 여부를 바꿀 참가자의 회원 ID") Long userId);

	@Operation(summary = "경기 결과 신고",
			description = """
					신고 화면(MCH-05-06)의 [제출하기]에서 씁니다. 확정된 결과를 참가자 한 명이 한 번만 신고할 수 있고, 취소할 수 없습니다.

					- 참가자의 3/4 이상이 신고하면 결과가 무효가 되고 모두 0포인트가 됩니다. 남은 신고 수는 `report.requiredCount - report.count`입니다.
					- 확정 7일 뒤인 `report.closesAt`부터는 신고할 수 없습니다.
					- 다른 참가자가 신고한 사유와 내용은 응답에 넣지 않습니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "신고 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = @ExampleObject(name = "신고", value = MatchResultExamples.REPORTED))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "사유가 없거나, 기타인데 내용이 10자보다 짧거나 100자보다 깁니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = {
								@ExampleObject(name = "신고 내용 오류", value = MatchResultExamples.REPORT_DETAIL_REQUIRED),
								@ExampleObject(name = "형식 오류", value = MatchDiscoveryExamples.BAD_REQUEST)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "없는 매치이거나, 취소된 매치이거나, 내가 참가하지 않은 매치이거나, 나 말고 참가한 사람이 없는 매치입니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "볼 수 없는 매치", value = MatchDiscoveryExamples.MATCH_NOT_FOUND))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
					description = "아직 확정되지 않았거나, 이미 무효이거나, 이미 신고했거나, 신고 기간이 지났습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = {
								@ExampleObject(name = "경기 종료 전", value = MatchResultExamples.MATCH_NOT_ENDED),
								@ExampleObject(name = "확정 전", value = MatchResultExamples.RESULT_NOT_CONFIRMED),
								@ExampleObject(name = "이미 무효", value = MatchResultExamples.RESULT_VOID),
								@ExampleObject(name = "이미 신고함", value = MatchResultExamples.RESULT_ALREADY_REPORTED),
								@ExampleObject(name = "신고 기간 지남", value = MatchResultExamples.REPORT_CLOSED)
							}))
	})
	ResponseEntity<ApiResponse<MatchResultResponse>> report(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "매치 ID") Long matchId,
			@Valid MatchResultReportRequest request);
}
