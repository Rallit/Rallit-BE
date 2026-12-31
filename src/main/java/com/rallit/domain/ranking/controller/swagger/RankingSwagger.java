package com.rallit.domain.ranking.controller.swagger;

import com.rallit.domain.ranking.dto.PreviousRankingResponse;
import com.rallit.domain.ranking.dto.RankingResponse;
import com.rallit.domain.ranking.dto.RankingSummaryResponse;
import com.rallit.domain.ranking.enums.RankingPeriod;
import com.rallit.domain.ranking.enums.RankingSort;
import com.rallit.domain.user.controller.swagger.PlayerSwagger;
import com.rallit.domain.user.controller.swagger.UserSwagger;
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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "랭킹", description = "확정된 랭킹 매치의 점수를 더한 이번 주와 이번 달 순위입니다.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
		@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
				description = "서비스 Bearer 토큰 누락, 만료 또는 인증 실패",
				content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
						schema = @Schema(implementation = ApiResponse.class),
						examples = @ExampleObject(name = "인증 필요", value = RankingExamples.UNAUTHORIZED))),
		@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403",
				description = "온보딩을 완료하지 않은 회원",
				content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
						schema = @Schema(implementation = ApiResponse.class),
						examples = @ExampleObject(value = UserSwagger.ONBOARDING_REQUIRED_EXAMPLE)))
})
public interface RankingSwagger {

	@Operation(summary = "순위표 조회",
			description = """
					플레이어 랭킹(PLY-05-01)의 순위표와 이번 주 TOP 3에서 씁니다. TOP 3는 `period=WEEK&size=3`으로 조회합니다.

					- 주는 월요일 0시, 달은 1일 0시(서울)에 새로 시작합니다. 경기한 날이 아니라 결과가 확정된 때(경기 종료 72시간 뒤)가 속한 기간에 들어갑니다.
					- 확정된 결과가 신고로 무효가 되면 바로 순위에서 빠집니다.
					- 점수나 경기 수가 같으면 순위도 같습니다. TOP 3 카드의 순위는 자리 순서가 아니라 `rank`로 표시합니다.
					- 같은 순위에서는 점수가 높은 회원, 마지막 결과가 먼저 확정된 회원 순으로 나옵니다.
					- 노쇼만 있는 회원도 순위가 있습니다. 탈퇴한 회원은 나오지 않습니다.
					- 순위에 오른 회원이 없으면 `players.items`와 `nearMe`는 빈 목록이고 `players.totalElements`는 0입니다.
					- 목록의 범위를 벗어난 `page`는 빈 `items`를 반환합니다. `page`는 10000까지 보낼 수 있고 그보다 크면 400입니다.
					""")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
			useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					examples = {
						@ExampleObject(name = "순위표", value = RankingExamples.LIST),
						@ExampleObject(name = "순위 없음", value = RankingExamples.EMPTY_LIST)
					}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
			description = "`period`, `sort`, `page`, `size` 값 오류",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	ResponseEntity<ApiResponse<RankingResponse>> list(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "이번 주는 `WEEK`, 이번 달은 `MONTH`") RankingPeriod period,
			@Parameter(description = "포인트순은 `POINTS`, 참여순은 `MATCHES`") RankingSort sort,
			@Parameter(description = "0부터 시작하는 페이지") @Min(0) @Max(10000) int page,
			@Parameter(description = "페이지당 요청할 최대 항목 수") @Min(1) @Max(50) int size);

	@Operation(summary = "내 순위 조회",
			description = """
					플레이어 랭킹(PLY-05-01)의 내 순위 카드에서 씁니다. 순위표의 정렬과 상관없이 언제나 포인트순 순위입니다.

					- 이 기간에 확정된 랭킹 매치가 없으면 `rank`가 null입니다. 미참여 표시는 `rank`로 구분합니다.
					- 노쇼만 있으면 `rank`가 있고 `matchCount`는 0입니다. `winRate`는 참석이나 노쇼만 있어도 null입니다.
					""")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
			useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					examples = {
						@ExampleObject(name = "순위 있음", value = RankingExamples.MINE),
						@ExampleObject(name = "미참여", value = RankingExamples.UNRANKED)
					}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "`period` 값 오류",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	ResponseEntity<ApiResponse<RankingSummaryResponse>> mine(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "이번 주는 `WEEK`, 이번 달은 `MONTH`") RankingPeriod period);

	@Operation(summary = "회원 순위 조회",
			description = """
					프로필(MY-01-08)의 랭킹 카드에서 씁니다. 월간과 주간 칩은 `period`로 바꿉니다. 응답은 내 순위 조회와 같고, 내 회원 ID로도 조회할 수 있습니다.

					- `rank`, `rankChange`, `points`는 포인트순 순위표의 값과 같습니다.
					- 이 기간에 확정된 랭킹 매치가 없는 회원은 404가 아니라 `rank`가 null인 200입니다.
					- 탈퇴했거나 온보딩을 마치지 않았거나 없는 회원은 404입니다.
					- 지난달 순위 배지와 나와의 전적은 공개 프로필 조회(`GET /api/v1/users/{userId}/profile`)에 있습니다.
					""")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
			useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					examples = {
						@ExampleObject(name = "순위 있음", value = RankingExamples.PLAYER),
						@ExampleObject(name = "미참여", value = RankingExamples.UNRANKED)
					}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
			description = "`userId`, `period` 값 오류",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "조회할 수 없는 회원",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class),
					examples = @ExampleObject(value = PlayerSwagger.USER_NOT_FOUND_EXAMPLE)))
	ResponseEntity<ApiResponse<RankingSummaryResponse>> player(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "조회할 회원 ID", example = "1") Long userId,
			@Parameter(description = "이번 주는 `WEEK`, 이번 달은 `MONTH`") RankingPeriod period);

	@Operation(summary = "지난 순위 조회",
			description = """
					랭킹 경기가 없을 때(PLY-05-04)의 지난주 결과 카드에서 씁니다. 포인트순 순위입니다.

					- 새로운 주가 시작돼 이번 주 순위표의 `players.totalElements`가 0일 때 카드를 보여 줍니다.
					- 지난 기간에도 순위에 오른 회원이 없으면 `winner`가 null입니다. 이때는 카드를 보여 주지 않습니다.
					- 확정된 결과는 7일 동안 신고로 무효가 될 수 있어 지난 순위도 바뀔 수 있습니다.
					""")
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
			useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					examples = {
						@ExampleObject(name = "지난 순위", value = RankingExamples.PREVIOUS),
						@ExampleObject(name = "지난 순위 없음", value = RankingExamples.NO_PREVIOUS)
					}))
	@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "`period` 값 오류",
			content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
					schema = @Schema(implementation = ApiResponse.class)))
	ResponseEntity<ApiResponse<PreviousRankingResponse>> previous(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "지난주는 `WEEK`, 지난달은 `MONTH`") RankingPeriod period);
}
