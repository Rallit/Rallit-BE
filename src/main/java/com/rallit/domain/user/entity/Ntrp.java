package com.rallit.domain.user.entity;

import java.math.BigDecimal;

public final class Ntrp {

  public static final BigDecimal LOWEST = BigDecimal.ONE;
  public static final BigDecimal HIGHEST = BigDecimal.valueOf(4);

  private static final BigDecimal STEP = new BigDecimal("0.5");

  private Ntrp() {
  }

  public static boolean isSupported(BigDecimal value) {
    return value != null
        && value.compareTo(LOWEST) >= 0
        && value.compareTo(HIGHEST) <= 0
        && value.remainder(STEP).signum() == 0;
  }
}
