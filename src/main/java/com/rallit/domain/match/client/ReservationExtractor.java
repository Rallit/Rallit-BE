package com.rallit.domain.match.client;

import java.time.LocalDate;
import java.util.List;

public interface ReservationExtractor {

	boolean isAvailable();

	Result extract(List<Image> images, LocalDate today);

	record Image(byte[] contents, String mediaType) {
	}

	record Reservation(boolean reservationDocument, boolean canceled, boolean multipleReservations,
			String courtName, String courtNumber, String useDate, String startTime, String endTime) {
	}

	enum Outcome {
		COMPLETED, REFUSED, TRUNCATED, INVALID_OUTPUT
	}

	record Result(Outcome outcome, Reservation reservation, String model, long inputTokens, long outputTokens) {
	}

	class UnavailableException extends RuntimeException {
		public UnavailableException(String message, Throwable cause) {
			super(message, cause);
		}
	}
}
