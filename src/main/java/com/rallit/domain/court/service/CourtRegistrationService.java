package com.rallit.domain.court.service;

import java.util.function.Supplier;

import com.rallit.domain.court.client.KakaoLocalClient;
import com.rallit.domain.court.dto.CourtRegisterRequest;
import com.rallit.domain.court.dto.CourtResponse;
import com.rallit.domain.court.entity.Court;
import com.rallit.domain.court.exception.CourtErrorStatus;
import com.rallit.domain.court.repository.CourtConstraintViolations;
import com.rallit.domain.court.repository.CourtRepository;
import com.rallit.domain.region.entity.Area;
import com.rallit.domain.region.repository.AreaRepository;
import com.rallit.global.apiPayload.exception.GeneralException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CourtRegistrationService {

	private static final int VERIFICATION_RADIUS_METERS = 100;
	private static final int VERIFICATION_PAGE_SIZE = 15;
	private static final int DISTRICT_CODE_LENGTH = 5;

	private final KakaoLocalClient kakao;
	private final CourtSearchRateLimiter rateLimiter;
	private final CourtRepository courts;
	private final AreaRepository areas;

	public Registration register(Long userId, CourtRegisterRequest request) {
		var existing = courts.findByKakaoPlaceId(request.kakaoPlaceId());
		if (existing.isPresent()) {
			return new Registration(CourtResponse.from(existing.get()), false);
		}
		rateLimiter.acquire(userId);
		var place = request(() -> kakao.searchKeyword(new KakaoLocalClient.KeywordSearch(request.name().strip(),
				request.latitude(), request.longitude(), VERIFICATION_RADIUS_METERS, true, 1, VERIFICATION_PAGE_SIZE)))
				.places().stream()
				.filter(candidate -> candidate.id().equals(request.kakaoPlaceId()))
				.findFirst()
				.orElseThrow(() -> new GeneralException(CourtErrorStatus.COURT_PLACE_NOT_VERIFIED));
		Area area = districtOf(place);
		try {
			var court = courts.saveAndFlush(Court.builder()
					.name(place.name())
					.address(place.address())
					.latitude(place.latitude())
					.longitude(place.longitude())
					.area(area)
					.kakaoPlaceId(place.id())
					.build());
			return new Registration(CourtResponse.from(court), true);
		} catch (DataIntegrityViolationException failure) {
			if (!CourtConstraintViolations.isKakaoPlaceConflict(failure)) {
				throw failure;
			}
			return new Registration(CourtResponse.from(courts.findByKakaoPlaceId(place.id())
					.orElseThrow(() -> failure)), false);
		}
	}

	private Area districtOf(KakaoLocalClient.Place place) {
		return request(() -> kakao.legalDistrictCode(place.latitude(), place.longitude()))
				.filter(code -> code.length() >= DISTRICT_CODE_LENGTH)
				.flatMap(code -> areas.findByCode(code.substring(0, DISTRICT_CODE_LENGTH)))
				.orElseThrow(() -> new GeneralException(CourtErrorStatus.COURT_UNSUPPORTED_AREA));
	}

	private static <T> T request(Supplier<T> call) {
		try {
			return call.get();
		} catch (KakaoLocalClient.UnavailableException failure) {
			throw new GeneralException(CourtErrorStatus.COURT_SEARCH_UNAVAILABLE, failure);
		}
	}

	public record Registration(CourtResponse court, boolean created) {
	}
}
