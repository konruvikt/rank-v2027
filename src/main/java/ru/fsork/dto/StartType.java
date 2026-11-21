package ru.fsork.dto;

import java.math.BigDecimal;

/**
 * Тип старта: раздельный или общий. От него зависит коэффициент чувствительности к месту k (раздел 3 README).
 */
public enum StartType {
  SEPARATE(new BigDecimal("0.15")),
  MASS(new BigDecimal("0.30"));

  private final BigDecimal coefficient;

  StartType(BigDecimal coefficient) {
    this.coefficient = coefficient;
  }

  public BigDecimal coefficient() {
    return coefficient;
  }
}
