package com.rallit.domain.court.service;

import java.math.BigDecimal;
import java.util.List;

import com.rallit.domain.court.client.KakaoLocalClient;
import com.rallit.domain.court.dto.CourtPlaceResponse;
import com.rallit.domain.court.enums.CourtSearchSort;
import com.rallit.domain.court.exception.CourtErrorStatus;
import com.rallit.global.apiPayload.PageResponse;
import com.rallit.global.apiPayload.exception.GeneralException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class CourtSearchService {

	public static final int DEFAULT_RADIUS_METERS = 5_000;
	public static final int MAX_PAGE = 44;
	static final String NEARBY_KEYWORD = "테니스장";
	private static final int CANDIDATE_COUNT = 5;
	private static final String TENNIS = "테니스";
	private static final String CATEGORY_SEPARATOR = " > ";

	private final KakaoLocalClient kakao;
	private final CourtSearchRateLimiter rateLimiter;

	public PageResponse<CourtPlaceResponse> search(Long userId, String keyword, BigDecimal latitude,
			BigDecimal longitude, Integer radiusMeters, CourtSearchSort sort, int page, int size) {
		if ((latitude == null) != (longitude == null)) {
			throw new GeneralException(CourtErrorStatus.COURT_SEARCH_LOCATION_REQUIRED);
		}
		boolean located = latitude != null;
		if (!located && (radiusMeters != null || sort == CourtSearchSort.DISTANCE)) {
			throw new GeneralException(CourtErrorStatus.COURT_SEARCH_LOCATION_REQUIRED);
		}
		if (!StringUtils.hasText(keyword) && !located) {
			throw new GeneralException(CourtErrorStatus.COURT_SEARCH_KEYWORD_REQUIRED);
		}
		String query = StringUtils.hasText(keyword) ? tennisQuery(keyword.strip()) : NEARBY_KEYWORD;
		boolean byDistance = sort == null ? located : sort == CourtSearchSort.DISTANCE;
		Integer radius = located ? (radiusMeters == null ? DEFAULT_RADIUS_METERS : radiusMeters) : null;
		rateLimiter.acquire(userId);
		var result = request(new KakaoLocalClient.KeywordSearch(query, latitude, longitude, radius, byDistance,
				page + 1, size));
		return new PageResponse<>(result.places().stream()
				.filter(CourtSearchService::isTennisPlace)
				.map(CourtPlaceResponse::from)
				.toList(), page, size, page < MAX_PAGE && !result.end(), result.pageableCount());
	}

	public List<CourtPlaceResponse> candidates(String courtName) {
		try {
			return kakao.searchKeyword(new KakaoLocalClient.KeywordSearch(tennisQuery(courtName.strip()), null, null, null,
					false, 1, CANDIDATE_COUNT)).places().stream()
					.filter(CourtSearchService::isTennisPlace)
					.map(CourtPlaceResponse::from)
					.toList();
		} catch (KakaoLocalClient.UnavailableException failure) {
			log.warn("Court candidates are unavailable", failure);
			return List.of();
		}
	}

	private static String tennisQuery(String keyword) {
		return keyword.contains(TENNIS) ? keyword : keyword + " " + TENNIS;
	}

	private static boolean isTennisPlace(KakaoLocalClient.Place place) {
		return place.categoryName() != null
				&& List.of(place.categoryName().split(CATEGORY_SEPARATOR)).contains(TENNIS);
	}

	private KakaoLocalClient.PlacePage request(KakaoLocalClient.KeywordSearch search) {
		try {
			return kakao.searchKeyword(search);
		} catch (KakaoLocalClient.UnavailableException failure) {
			throw new GeneralException(CourtErrorStatus.COURT_SEARCH_UNAVAILABLE, failure);
		}
	}
}
