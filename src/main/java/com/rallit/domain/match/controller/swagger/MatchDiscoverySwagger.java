package com.rallit.domain.match.controller.swagger;

import com.rallit.domain.match.dto.request.MatchDate;
import com.rallit.domain.match.dto.request.MatchTime;
import com.rallit.domain.match.dto.response.MatchDetailResponse;
import com.rallit.domain.match.dto.response.MatchListItemResponse;
import com.rallit.domain.match.enums.MatchSort;
import com.rallit.domain.match.enums.MatchType;
import com.rallit.global.apiPayload.ApiResponse;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.security.authentication.UserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "매치 조회")
@SecurityRequirement(name = "bearerAuth")
@MatchReadErrorResponses
public interface MatchDiscoverySwagger {

	@Operation(summary = "모집 중 매치 목록",
			description = """
					모집 중인 매치 중 모집 마감과 최종 마감(경기 시작 2시간 전)이 모두 지나지 않은 매치를 조회합니다.

					**정렬**

					- `RECOMMENDED`(기본값)는 추천순입니다. 내 활동 지역의 코트에서 열리는 매치, 모집 NTRP 범위에 내 NTRP가 드는 매치, 경기 시작 시각이 빠른 매치 순으로 정렬합니다. 활동 지역이 없으면 NTRP와 시작 시각으로 정렬합니다. 모집 NTRP를 정하지 않은 매치는 조회되지만 NTRP가 맞는 매치로 앞세우지 않습니다.
					- `EARLIEST`는 경기 시작 시각이 빠른 순입니다.
					- 앞의 기준이 모두 같으면 매치 ID가 작은 순입니다. 정렬은 매치를 걸러 내지 않습니다.

					**필터**

					- 필터는 모두 선택값입니다. 생략하거나 빈 값(`areaCodes=`)으로 보내면 조건이 없는 것으로 봅니다. 조건이 없으면 모집 중인 매치 전체를, 함께 보내면 모든 조건을 만족하는 매치만 조회합니다.
					- 회원의 선호 조건은 필터에 자동으로 적용하지 않습니다.
					- 날짜와 시간 조건은 서울 기준이고, 응답 시각은 UTC(`2026-11-15T05:00:00Z`)입니다.

					**페이지 응답**

					- `result.items` — 현재 페이지의 매치 목록
					- `result.totalElements` — 필터가 적용된 전체 매치 수
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
					description = "목록 조회 성공. 검색 결과가 없어도 첫 페이지는 빈 목록을 반환합니다.",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = {
									@ExampleObject(name = "모집 매치 목록", value = MatchDiscoveryExamples.LIST),
									@ExampleObject(name = "검색 결과 없음", value = MatchDiscoveryExamples.EMPTY_LIST)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "요청 형식, 시간 범위, 자치구, NTRP 범위 또는 페이지가 유효하지 않습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class), examples = {
									@ExampleObject(name = "잘못된 입력", value = MatchDiscoveryExamples.BAD_REQUEST),
									@ExampleObject(name = "잘못된 시간 범위", value = MatchDiscoveryExamples.INVALID_TIME_RANGE),
									@ExampleObject(name = "잘못된 자치구", value = MatchDiscoveryExamples.INVALID_SEARCH_AREA),
									@ExampleObject(name = "잘못된 NTRP 범위", value = MatchDiscoveryExamples.INVALID_SEARCH_NTRP),
									@ExampleObject(name = "페이지 범위 초과", value = MatchDiscoveryExamples.PAGE_OUT_OF_RANGE)
							}))
	})
	ResponseEntity<ApiResponse<PageResponse<MatchListItemResponse>>> list(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "정렬 기준. 추천순은 `RECOMMENDED`, 가장 빠른 매치순은 `EARLIEST`입니다.")
			MatchSort sort,
			@Parameter(description = "경기 시작일(서울 기준). 최대 14개. 선택한 날짜 중 하루라도 일치하면 포함합니다. "
					+ "`dates=2026-11-15&dates=2026-11-21` 또는 `dates=2026-11-15,2026-11-21`로 전달할 수 있습니다. "
					+ "생략하면 현재 모집 중인 향후 경기를 조회합니다.",
					array = @ArraySchema(schema = @Schema(type = "string", format = "date", example = "2026-11-15"),
							maxItems = 14))
			@Size(max = 14) List<@NotNull @Pattern(regexp = MatchDate.PATTERN) String> dates,
			@Parameter(description = "가장 이른 경기 시작 시각(HH:mm, 경계 포함). 선택한 모든 날짜에 적용하며, "
					+ "dates를 생략하면 모든 날짜에 적용합니다.",
					schema = @Schema(type = "string", example = "14:00"))
			@Pattern(regexp = "^$|" + MatchTime.PATTERN) String startTimeFrom,
			@Parameter(description = "가장 늦은 경기 종료 시각(HH:mm, 경계 포함). 선택한 모든 날짜에 적용하며, "
					+ "dates를 생략하면 모든 날짜에 적용합니다. `24:00`은 다음 날 자정입니다. "
					+ "시작 시각보다 늦어야 하며, startTimeFrom을 생략하면 00:00과 비교합니다.",
					schema = @Schema(type = "string", example = "18:00"))
			@Pattern(regexp = "^$|" + MatchTime.END_PATTERN) String startTimeTo,
			@Parameter(description = "경기 방식 중 하나 이상이 일치하면 포함합니다. "
					+ "`matchTypes=SINGLES&matchTypes=RALLY` 또는 `matchTypes=SINGLES,RALLY`로 전달할 수 있습니다.")
			List<@NotNull MatchType> matchTypes,
			@Parameter(description = "코트가 속한 자치구 코드. 최대 3개. 하나 이상 일치하면 포함합니다. "
					+ "`areaCodes=11440&areaCodes=11410` 또는 `areaCodes=11440,11410`으로 전달할 수 있습니다.",
					array = @ArraySchema(schema = @Schema(type = "string", example = "11440"), maxItems = 3))
			@Size(max = 3) List<@NotNull @Pattern(regexp = "[0-9]{5}") String> areaCodes,
			@Parameter(description = "희망 NTRP 최솟값. 1.0~4.0을 0.5 단위로 보냅니다. `maxNtrp` 없이 보낼 수 있습니다. "
					+ "모집 범위와 경계를 포함해 겹치면 포함하고, 모집 경계가 없는 쪽은 제한이 없는 것으로 봅니다.",
					schema = @Schema(type = "number", example = "2.5"))
			BigDecimal minNtrp,
			@Parameter(description = "희망 NTRP 최댓값. `minNtrp` 없이 보낼 수 있습니다. `4.0+`는 숫자 4.0으로 보냅니다.",
					schema = @Schema(type = "number", example = "3.5"))
			BigDecimal maxNtrp,
			@Parameter(description = "true이면 나와 같은 성별의 호스트가 동성만 모집으로 개설한 매치만 조회합니다.")
			boolean sameGenderOnly,
			@Parameter(description = "true이면 본인 개설, 진행 중이거나 거절된 신청, 모집 성별과 남은 자리를 확인해 "
					+ "내가 신청할 수 있는 매치만 목록과 전체 건수에 포함합니다. "
					+ "자리는 확인 대기와 참가 확정 인원을 세고 입금 대기 인원은 세지 않습니다.")
			boolean applicableOnly,
			@Parameter(description = "true이면 랭킹 매치만 조회합니다.")
			boolean rankedOnly,
			@Parameter(description = "0부터 시작하는 페이지. 첫 페이지 이후 결과 범위를 벗어나면 400입니다.")
			@Min(0) @Max(10000) int page,
			@Parameter(description = "페이지당 요청할 최대 항목 수")
			@Min(1) @Max(50) int size);

	@Operation(summary = "매치 상세",
			description = """
					목록에서 받은 매치 ID로 코트, 호스트, 참가자 정보를 조회합니다.

					응답 시각은 UTC(`2026-11-15T05:00:00Z`)입니다.

					**조회할 수 있는 회원**

					- 모집 중(`RECRUITING`)인 매치는 경기 시작 전까지 모든 회원이 조회할 수 있습니다. 모집이 마감돼도 같습니다.
					- 확정됐거나(`CONFIRMED`) 경기가 시작된 매치는 호스트, 자리를 잡은 신청자(확인 대기·참가 확정), 신청이 만료된 회원만 조회할 수 있습니다. 스스로 참가를 취소한 회원은 조회할 수 없습니다.
					- 경기가 끝난 뒤에도 호스트, 참가 확정자, 신청이 만료된 회원은 계속 조회할 수 있습니다.
					- 취소된 매치(`CANCELED`)는 호스트, 매치 취소로 신청이 취소된 회원, 매치가 취소되기 전에 신청이 만료된 회원만 조회할 수 있습니다.
					- 조회할 수 없는 매치는 모두 `404 MATCH_NOT_FOUND`로 응답합니다.

					**매치 상태**

					- `matchStatus`는 `RECRUITING`(모집 중), `CONFIRMED`(확정), `COMPLETED`(경기 종료), `CANCELED`(취소)입니다. 확정된 매치는 경기가 끝나면 1분 안팎으로 `COMPLETED`가 됩니다.

					**참가자**

					- `participants`에는 호스트와 자리를 잡은 회원(확인 대기·참가 확정)이 있습니다. 호스트가 맨 앞이고 나머지는 신청한 순서입니다.
					- 취소된 매치는 참가 신청이 모두 취소되므로 호스트만 있습니다.

					**신청 상태**

					- 모집 중이고 모집 마감과 최종 마감(경기 시작 2시간 전)이 모두 지나지 않았으면 `recruitmentOpen` 값이 `true`입니다.
					- 조회 시점에 현재 회원이 신청할 수 있으면 `canApply` 값이 `true`입니다. 신청할 수 없는 이유는 `applicationBlockReason` 필드에 표시됩니다.
					- 확정됐거나 완료되거나 취소된 매치는 마감 전이어도 `recruitmentOpen`과 `canApply`가 `false`이고 `applicationBlockReason`은 `MATCH_RECRUITMENT_CLOSED`입니다. 경기가 시작된 매치도 같으며, 이때 `matchStatus`는 `RECRUITING`으로 남아 있을 수 있습니다.
					- 내 신청이 진행 중이면 `myApplicationStatus`에 상태가 표시됩니다. `PENDING`(수락 대기), `PAYMENT_PENDING`(입금 대기), `PAYMENT_REPORTED`(확인 대기), `CONFIRMED`(참가 확정)이며, 신청하지 않았거나 거절, 취소, 만료됐으면 `null`입니다. 모집이 마감돼도 같은 기준입니다.

					참가 신청은 같은 매치 ID로 `POST /api/v1/matches/{matchId}/applications`를 호출합니다.
					""")
	@ApiResponses({
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
					description = "상세 조회 성공",
					useReturnTypeSchema = true, content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							examples = {
									@ExampleObject(name = "신청 가능", value = MatchDiscoveryExamples.DETAIL),
									@ExampleObject(name = "확정된 매치", summary = "참가 확정자가 조회한 확정된 매치",
											value = MatchDiscoveryExamples.CONFIRMED_DETAIL),
									@ExampleObject(name = "경기가 시작된 매치",
											summary = "호스트가 조회한, 모집 중으로 남은 채 경기가 시작된 매치",
											value = MatchDiscoveryExamples.STARTED_DETAIL),
									@ExampleObject(name = "취소된 매치", summary = "호스트가 조회한 취소된 매치",
											value = MatchDiscoveryExamples.CANCELED_DETAIL)
							})),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
					description = "매치 ID는 양의 정수여야 합니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "잘못된 입력", value = MatchDiscoveryExamples.BAD_REQUEST))),
			@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
					description = "매치가 없거나, 확정·취소됐거나 경기가 시작된 매치를 조회할 수 없는 회원이 조회했습니다.",
					content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
							schema = @Schema(implementation = ApiResponse.class),
							examples = @ExampleObject(name = "조회 불가", value = MatchDiscoveryExamples.MATCH_NOT_FOUND)))
	})
	ResponseEntity<ApiResponse<MatchDetailResponse>> detail(
			@Parameter(hidden = true) UserDetails principal,
			@Parameter(description = "목록 응답의 matchId", example = "42")
			@Positive Long matchId);
}
