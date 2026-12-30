package com.rallit.domain.match.controller.swagger;

import com.rallit.domain.match.dto.response.FinishedMatchResponse;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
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

@Tag(name = "매치 조회")
@SecurityRequirement(name = "bearerAuth")
public interface MyMatchSwagger {

	@Operation(summary = "경기가 끝난 내 매치 목록",
			description = """
					홈의 "경기를 마치셨나요?" 배너(MCH-05-00)와 배너에서 들어가는 종료 매치 목록에서 씁니다.

					- 내가 연 매치와 내 신청이 참가 확정(`CONFIRMED`)인 매치 중 경기가 끝난 지 72시간이 지나지 않은 매치가 나옵니다.
					- 취소된 매치와 호스트 말고 참가 확정자가 한 명도 없는 매치는 나오지 않습니다.
					- 매치 상태(`matchStatus`)로 거르지 않습니다. 경기가 끝나도 `RECRUITING`으로 남은 매치도 나옵니다.
					- 결과를 입력한 매치도 확정되기 전까지 그대로 나옵니다. 입력한 결과는 `GET /api/v1/matches/{matchId}/result`로 봅니다.
					- `resultConfirmAt`(경기 종료 72시간 뒤)이 빠른 순이고, 같으면 매치 ID가 작은 순입니다.
					- `match`는 홈의 매치 목록 항목과 같은 형식입니다.
					- 배너는 `totalElements`가 1 이상일 때 띄우면 됩니다. 배너만 판단할 때는 `size=1`로 호출하세요.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = {
									@ExampleObject(name = "종료 매치 있음", value = MatchDiscoveryExamples.FINISHED_LIST),
									@ExampleObject(name = "종료 매치 없음", value = MatchDiscoveryExamples.EMPTY_LIST)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "페이지 값이 올바르지 않거나 결과 범위를 벗어났습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "잘못된 페이지 값", value = MatchDiscoveryExamples.BAD_REQUEST),
									@ExampleObject(name = "페이지 범위 초과",
											value = MatchDiscoveryExamples.PAGE_OUT_OF_RANGE)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
					description = "서비스 Bearer 토큰 누락, 만료 또는 인증 실패",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "인증 필요", value = MatchDiscoveryExamples.UNAUTHORIZED)))
	})
	ResponseEntity<ApiResponse<PageResponse<FinishedMatchResponse>>> finished(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "0부터 시작하는 페이지. 첫 페이지 이후 결과 범위를 벗어나면 400입니다.")
			@Min(0) @Max(10000) int page,
			@Parameter(description = "페이지당 요청할 최대 항목 수")
			@Min(1) @Max(50) int size);
}
