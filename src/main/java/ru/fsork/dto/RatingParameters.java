package ru.fsork.dto;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Параметры расчёта рейтинга: вес нового старта α и штраф за пропуск/снятие β.
 */
public record RatingParameters(BigDecimal alpha, BigDecimal beta) {

  public RatingParameters {
    Objects.requireNonNull(alpha, "Параметр α не указан");
    Objects.requireNonNull(beta, "Параметр β не указан");
    if (alpha.signum() <= 0 || alpha.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException("Параметр α должен быть больше 0 и не больше 1");
    }
    if (beta.signum() < 0 || beta.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException("Параметр β должен быть от 0 до 1 включительно");
    }
  }
}
