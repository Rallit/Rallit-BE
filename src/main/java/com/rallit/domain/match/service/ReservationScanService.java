package com.rallit.domain.match.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import com.rallit.domain.court.service.CourtSearchService;
import com.rallit.domain.image.dto.ImageUploadRequest;
import com.rallit.domain.image.dto.ImageUploadResponse;
import com.rallit.domain.image.enums.ImageUploadPurpose;
import com.rallit.domain.image.service.ImageUploadService;
import com.rallit.domain.match.client.ReservationExtractor;
import com.rallit.domain.match.dto.response.ReservationScanResponse;
import com.rallit.domain.match.enums.ReservationScanFailureReason;
import com.rallit.domain.match.enums.ReservationScanStatus;
import com.rallit.domain.match.exception.MatchErrorStatus;
import com.rallit.global.apiPayload.exception.GeneralException;
import com.rallit.global.config.ReservationScanProperties;
import com.rallit.global.config.TimeConfig;
import com.rallit.global.ratelimit.RedisRateLimiter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReservationScanService {

	private static final String RATE_LIMIT_NAME = "reservation-scan";
	private static final Pattern START_TIME = Pattern.compile("(?:[01][0-9]|2[0-3]):00");
	private static final Pattern END_TIME = Pattern.compile("(?:[01][0-9]|2[0-3]):00|24:00");
	private static final int COURT_NAME_MAX_LENGTH = 100;
	private static final int COURT_NUMBER_MAX_LENGTH = 20;
	private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

	private final ImageUploadService uploads;
	private final ReservationScanImages images;
	private final ReservationExtractor extractor;
	private final CourtSearchService courts;
	private final RedisRateLimiter rateLimiter;
	private final ReservationScanProperties properties;
	private final Clock clock;

	public ImageUploadResponse initiateUpload(Long userId, ImageUploadRequest request) {
		requireAvailable();
		return uploads.initiate(userId, userId, ImageUploadPurpose.RESERVATION_SCAN, request);
	}

	public ReservationScanResponse scan(Long userId, UUID uploadId) {
		requireAvailable();
		boolean acquired;
		try {
			acquired = rateLimiter.tryAcquire(RATE_LIMIT_NAME, userId, properties.requestsPerMinute());
		} catch (DataAccessException failure) {
			throw new GeneralException(MatchErrorStatus.RESERVATION_SCAN_UNAVAILABLE, failure);
		}
		if (!acquired) {
			throw new GeneralException(MatchErrorStatus.RESERVATION_SCAN_RATE_LIMITED);
		}
		var slices = uploads.consume(userId, ImageUploadPurpose.RESERVATION_SCAN, uploadId, images::slice);
		LocalDate today = LocalDate.ofInstant(clock.instant(), TimeConfig.SERVICE_ZONE);
		long started = System.nanoTime();
		ReservationExtractor.Result result;
		try {
			result = extractor.extract(slices, today);
		} catch (ReservationExtractor.UnavailableException failure) {
			log.warn("Reservation scan failed: reason={}, images={}, latencyMs={}", failure.getMessage(), slices.size(),
					elapsedMillis(started));
			throw new GeneralException(MatchErrorStatus.RESERVATION_SCAN_UNAVAILABLE, failure);
		}
		long latency = elapsedMillis(started);
		var response = response(result, today);
		log.info("Reservation scan finished: model={}, outcome={}, status={}, failureReason={}, images={}, "
				+ "inputTokens={}, outputTokens={}, estimatedCostUsd={}, latencyMs={}", result.model(), result.outcome(),
				response.status(), response.failureReason(), slices.size(), result.inputTokens(), result.outputTokens(),
				cost(result), latency);
		return response;
	}

	private void requireAvailable() {
		if (!properties.enabled() || !extractor.isAvailable()) {
			throw new GeneralException(MatchErrorStatus.RESERVATION_SCAN_UNAVAILABLE);
		}
	}

	private ReservationScanResponse response(ReservationExtractor.Result result, LocalDate today) {
		var reservation = result.reservation();
		if (result.outcome() != ReservationExtractor.Outcome.COMPLETED || reservation == null) {
			return ReservationScanResponse.failed(ReservationScanFailureReason.UNRECOGNIZED);
		}
		if (!reservation.reservationDocument()) {
			return ReservationScanResponse.failed(ReservationScanFailureReason.NOT_RESERVATION);
		}
		if (reservation.canceled()) {
			return ReservationScanResponse.failed(ReservationScanFailureReason.CANCELED);
		}
		if (reservation.multipleReservations()) {
			return ReservationScanResponse.failed(ReservationScanFailureReason.MULTIPLE_RESERVATIONS);
		}
		String courtName = text(reservation.courtName(), COURT_NAME_MAX_LENGTH);
		String courtNumber = text(reservation.courtNumber(), COURT_NUMBER_MAX_LENGTH);
		String date = date(reservation.useDate(), today);
		String startTime = matching(reservation.startTime(), START_TIME);
		String endTime = matching(reservation.endTime(), END_TIME);
		if (startTime != null && endTime != null && startTime.compareTo(endTime) >= 0) {
			startTime = null;
			endTime = null;
		}
		if (courtName == null && courtNumber == null && date == null && startTime == null && endTime == null) {
			return ReservationScanResponse.failed(ReservationScanFailureReason.UNRECOGNIZED);
		}
		return new ReservationScanResponse(ReservationScanStatus.RECOGNIZED, null, courtName, courtNumber, date,
				startTime, endTime, courtName == null ? List.of() : courts.candidates(courtName));
	}

	private static String text(String value, int maxLength) {
		if (!StringUtils.hasText(value)) return null;
		String stripped = value.strip();
		return stripped.length() <= maxLength ? stripped : null;
	}

	private static String date(String value, LocalDate today) {
		if (value == null) return null;
		try {
			var date = LocalDate.parse(value);
			boolean openable = !date.isBefore(today)
					&& !date.isAfter(today.plusDays(MatchCreationRules.RESERVABLE_DAYS_AHEAD));
			return openable ? date.toString() : null;
		} catch (DateTimeParseException invalid) {
			return null;
		}
	}

	private static String matching(String value, Pattern pattern) {
		return value != null && pattern.matcher(value).matches() ? value : null;
	}

	private BigDecimal cost(ReservationExtractor.Result result) {
		return properties.inputPricePerMillionTokens().multiply(BigDecimal.valueOf(result.inputTokens()))
				.add(properties.outputPricePerMillionTokens().multiply(BigDecimal.valueOf(result.outputTokens())))
				.divide(MILLION, 6, RoundingMode.HALF_UP);
	}

	private static long elapsedMillis(long started) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
	}
}
