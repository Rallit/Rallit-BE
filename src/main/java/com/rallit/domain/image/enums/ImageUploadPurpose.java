package com.rallit.domain.image.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ImageUploadPurpose {
  PROFILE("profile-images/", 320, 320, true, 4_096),
  COURT("court-thumbnails/", 1440, 810, true, 4_096),
  RESERVATION_EVIDENCE("reservation-evidence/", 2048, 2048, false, 4_096),
  RESERVATION_SCAN("reservation-scans/", 2576, 12_000, false, 12_000);

  private final String prefix;
  private final int outputWidth;
  private final int outputHeight;
  private final boolean cropped;
  private final int maxSourceHeight;
}
